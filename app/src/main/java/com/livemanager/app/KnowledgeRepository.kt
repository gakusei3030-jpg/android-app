package com.livemanager.app

import android.content.ContentValues
import java.util.UUID

data class KnowledgeGroup(val id:String,val name:String,val parentId:String?)
data class KnowledgePage(val id:String,val groupId:String?,val title:String,val markdown:String,val updatedAt:String,val tags:List<String> = emptyList())
data class KnowledgeLink(val title:String,val pageId:String?,val resolved:Boolean)\ndata class KnowledgeEntityLink(val type:String,val entityId:String,val label:String)

class KnowledgeRepository(private val helper:LiveManagerDatabase) {
    fun createGroup(name:String,parentId:String?=null):String {
        val clean=knowledgeName(name); val id=UUID.randomUUID().toString()
        helper.writableDatabase.insertOrThrow("knowledge_groups",null,ContentValues().apply{put("id",id);put("name",clean);put("parent_id",parentId)})
        return id
    }
    fun listGroups():List<KnowledgeGroup> {
        val out=mutableListOf<KnowledgeGroup>()
        helper.readableDatabase.query("knowledge_groups",arrayOf("id","name","parent_id"),null,null,null,null,"name COLLATE NOCASE").use{c->while(c.moveToNext())out+=KnowledgeGroup(c.getString(0),c.getString(1),if(c.isNull(2))null else c.getString(2))}
        return out
    }
    fun renameGroup(id:String,name:String):Boolean {
        val clean=knowledgeName(name)
        return helper.writableDatabase.update("knowledge_groups",ContentValues().apply{
            put("name",clean);put("updated_at",java.time.Instant.now().toString())
        },"id=?",arrayOf(id))==1
    }
    fun moveGroup(id:String,parentId:String?):Boolean {
        require(parentId!=id){"لا يمكن جعل المجموعة ابنة لنفسها"}
        val db=helper.writableDatabase
        if(parentId!=null) {
            var cursor:String?=parentId
            val visited=mutableSetOf<String>()
            while(cursor!=null) {
                require(cursor!=id){"لا يمكن نقل المجموعة داخل أحد فروعها"}
                require(visited.add(cursor)){"يوجد تسلسل مجموعات دائري"}
                cursor=db.rawQuery("SELECT parent_id FROM knowledge_groups WHERE id=?",arrayOf(cursor)).use{
                    if(!it.moveToFirst()) throw IllegalArgumentException("المجموعة الأب غير موجودة")
                    if(it.isNull(0)) null else it.getString(0)
                }
            }
        }
        return db.update("knowledge_groups",ContentValues().apply{
            if(parentId==null)putNull("parent_id")else put("parent_id",parentId)
            put("updated_at",java.time.Instant.now().toString())
        },"id=?",arrayOf(id))==1
    }
    /** Deleting a group keeps its pages and child groups, moving them to the ungrouped level. */
    fun deleteGroup(id:String):Boolean=helper.writableDatabase.delete("knowledge_groups","id=?",arrayOf(id))==1
    fun savePage(title:String,markdown:String,id:String?=null,groupId:String?=null,tags:List<String> = emptyList()):String {
        val db=helper.writableDatabase; val pageId=id?:UUID.randomUUID().toString(); val cleanTitle=knowledgeName(title)
        db.beginTransaction()
        try {
            val oldTitle = if(id==null) null else db.rawQuery("SELECT title FROM knowledge_pages WHERE id=?",arrayOf(pageId)).use {
                if(it.moveToFirst()) it.getString(0) else throw IllegalStateException("الصفحة غير موجودة")
            }
            val values=ContentValues().apply{put("id",pageId);put("group_id",groupId);put("title",cleanTitle);put("body_markdown",markdown);put("updated_at",java.time.Instant.now().toString())}
            if(id==null) db.insertOrThrow("knowledge_pages",null,values) else check(db.update("knowledge_pages",values,"id=?",arrayOf(id))==1){"الصفحة غير موجودة"}
            if(oldTitle!=null && !oldTitle.equals(cleanTitle,true)) {
                val incoming=mutableListOf<Pair<String,String>>()
                db.rawQuery("SELECT source_page_id,target_title FROM knowledge_links WHERE target_page_id=?",arrayOf(pageId)).use { c ->
                    while(c.moveToNext()) incoming += c.getString(0) to c.getString(1)
                }
                incoming.forEach { (sourceId,linkedTitle) ->
                    val collision=db.rawQuery("SELECT 1 FROM knowledge_links WHERE source_page_id=? AND target_title=? COLLATE NOCASE",arrayOf(sourceId,cleanTitle)).use { it.moveToFirst() }
                    if(collision) {
                        db.update("knowledge_links",ContentValues().apply { put("target_page_id",pageId) },"source_page_id=? AND target_title=? COLLATE NOCASE",arrayOf(sourceId,cleanTitle))
                        db.delete("knowledge_links","source_page_id=? AND target_title=?",arrayOf(sourceId,linkedTitle))
                    } else {
                        db.update("knowledge_links",ContentValues().apply { put("target_title",cleanTitle) },"source_page_id=? AND target_title=?",arrayOf(sourceId,linkedTitle))
                    }
                    val source=db.rawQuery("SELECT body_markdown FROM knowledge_pages WHERE id=?",arrayOf(sourceId)).use { c -> if(c.moveToFirst()) c.getString(0) else null }
                    if(source!=null) {
                        val targetPattern=Regex("\\[\\[\${Regex.escape(oldTitle)}(?=\\||\\]\\])",RegexOption.IGNORE_CASE)
                        val rewritten=targetPattern.replace(source) { match -> "[[${cleanTitle}" }
                        if(rewritten!=source) db.update("knowledge_pages",ContentValues().apply { put("body_markdown",rewritten);put("updated_at",java.time.Instant.now().toString()) },"id=?",arrayOf(sourceId))
                    }
                }
            }
            db.delete("knowledge_page_tags","page_id=?",arrayOf(pageId))
            tags.map(String::trim).filter(String::isNotEmpty).distinctBy{it.lowercase()}.forEach { tag ->
                val tagId=db.rawQuery("SELECT id FROM knowledge_tags WHERE name=? COLLATE NOCASE",arrayOf(tag)).use{if(it.moveToFirst())it.getString(0)else null}
                    ?: UUID.randomUUID().toString().also{db.insertOrThrow("knowledge_tags",null,ContentValues().apply{put("id",it);put("name",tag)})}
                db.insertOrThrow("knowledge_page_tags",null,ContentValues().apply{put("page_id",pageId);put("tag_id",tagId)})
            }
            db.delete("knowledge_links","source_page_id=?",arrayOf(pageId))
            Regex("\\[\\[([^]|]+)(?:\\|[^]]*)?]]").findAll(markdown).map{it.groupValues[1].trim()}.filter(String::isNotEmpty).distinctBy{it.lowercase()}.forEach{target->
                val targetId=db.rawQuery("SELECT id FROM knowledge_pages WHERE title=? COLLATE NOCASE AND id<>? LIMIT 1",arrayOf(target,pageId)).use{if(it.moveToFirst())it.getString(0)else null}
                db.insertOrThrow("knowledge_links",null,ContentValues().apply{put("source_page_id",pageId);if(targetId==null)putNull("target_page_id")else put("target_page_id",targetId);put("target_title",target)})
            }
            // Resolve links that were previously broken when a page with that title is created or renamed.
            db.rawQuery("SELECT source_page_id,target_title FROM knowledge_links WHERE target_page_id IS NULL AND source_page_id<>?",arrayOf(pageId)).use{c->
                val pending=mutableListOf<Pair<String,String>>();while(c.moveToNext())if(c.getString(1).equals(cleanTitle,true))pending+=c.getString(0) to c.getString(1)
                pending.forEach{(source,_) -> db.update("knowledge_links",ContentValues().apply{put("target_page_id",pageId)},"source_page_id=? AND target_title=? COLLATE NOCASE",arrayOf(source,cleanTitle))}
            }
            db.setTransactionSuccessful()
        } finally {db.endTransaction()}
        return pageId
    }
    fun search(query:String):List<KnowledgePage> {
        val out=mutableListOf<KnowledgePage>();val q=query.trim();val pattern="%$q%"
        helper.readableDatabase.rawQuery("SELECT DISTINCT p.id,p.group_id,p.title,p.body_markdown,p.updated_at FROM knowledge_pages p LEFT JOIN knowledge_page_tags pt ON pt.page_id=p.id LEFT JOIN knowledge_tags t ON t.id=pt.tag_id WHERE ?='' OR p.title LIKE ? OR p.body_markdown LIKE ? OR t.name LIKE ? ORDER BY p.updated_at DESC,p.title COLLATE NOCASE",arrayOf(q,pattern,pattern,pattern)).use{c->
            while(c.moveToNext()){val id=c.getString(0);out+=KnowledgePage(id,if(c.isNull(1))null else c.getString(1),c.getString(2),c.getString(3),c.getString(4),tags(id))}
        };return out
    }
    fun getPage(id:String):KnowledgePage?=search("").firstOrNull{it.id==id}
    fun tags(pageId:String):List<String>{val out=mutableListOf<String>();helper.readableDatabase.rawQuery("SELECT t.name FROM knowledge_tags t JOIN knowledge_page_tags pt ON pt.tag_id=t.id WHERE pt.page_id=? ORDER BY t.name COLLATE NOCASE",arrayOf(pageId)).use{c->while(c.moveToNext())out+=c.getString(0)};return out}
    fun links(pageId:String):List<KnowledgeLink>{val out=mutableListOf<KnowledgeLink>();helper.readableDatabase.query("knowledge_links",arrayOf("target_title","target_page_id"),"source_page_id=?",arrayOf(pageId),null,null,"target_title COLLATE NOCASE").use{c->while(c.moveToNext())out+=KnowledgeLink(c.getString(0),if(c.isNull(1))null else c.getString(1),!c.isNull(1))};return out}
    fun backlinks(pageId:String):List<KnowledgePage>{val out=mutableListOf<KnowledgePage>();helper.readableDatabase.rawQuery("SELECT p.id,p.group_id,p.title,p.body_markdown,p.updated_at FROM knowledge_pages p JOIN knowledge_links l ON l.source_page_id=p.id WHERE l.target_page_id=? ORDER BY p.title COLLATE NOCASE",arrayOf(pageId)).use{c->while(c.moveToNext()){val id=c.getString(0);out+=KnowledgePage(id,if(c.isNull(1))null else c.getString(1),c.getString(2),c.getString(3),c.getString(4),tags(id))}};return out}
    fun deletePage(id:String):Boolean=helper.writableDatabase.delete("knowledge_pages","id=?",arrayOf(id))==1

    fun linkEntity(pageId:String,type:String,entityId:String):Boolean {
        val source = when(type) {
            "project" -> "projects" to "name"
            "journal" -> "journal_entries" to "title"
            "task_template" -> "task_templates" to "name"
            "daily_task" -> "daily_tasks" to "name_snapshot"
            else -> throw IllegalArgumentException("نوع الارتباط غير مدعوم")
        }
        val db=helper.writableDatabase
        val label=db.rawQuery("SELECT ${source.second} FROM ${source.first} WHERE id=?",arrayOf(entityId)).use {
            require(it.moveToFirst()) { "العنصر المراد ربطه غير موجود" }
            it.getString(0)
        }
        return db.insertWithOnConflict("knowledge_entity_links",null,ContentValues().apply {
            put("page_id",pageId);put("entity_type",type);put("entity_id",entityId);put("label_snapshot",label)
        },android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)!=-1L
    }

    fun entityLinks(pageId:String):List<KnowledgeEntityLink> {
        val out=mutableListOf<KnowledgeEntityLink>()
        helper.readableDatabase.query("knowledge_entity_links",arrayOf("entity_type","entity_id","label_snapshot"),"page_id=?",arrayOf(pageId),null,null,"entity_type,label_snapshot COLLATE NOCASE").use {
            while(it.moveToNext()) out+=KnowledgeEntityLink(it.getString(0),it.getString(1),it.getString(2))
        }
        return out
    }

    fun unlinkEntity(pageId:String,type:String,entityId:String):Boolean =
        helper.writableDatabase.delete("knowledge_entity_links","page_id=? AND entity_type=? AND entity_id=?",arrayOf(pageId,type,entityId))==1
}
private fun knowledgeName(value:String)=value.trim().also{require(it.isNotEmpty()){"الاسم مطلوب"}}
