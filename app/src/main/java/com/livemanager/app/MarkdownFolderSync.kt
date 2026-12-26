package com.livemanager.app

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.security.MessageDigest

data class MarkdownSyncResult(val exported:Int,val imported:Int,val updatedFromFiles:Int,val conflicts:List<String>,val missingFiles:List<String>)

/**
 * Two-way sync for a user-selected SAF folder. A three-way hash comparison prevents
 * either side from silently overwriting edits made since the last successful sync.
 */
class MarkdownFolderSync(
    private val context:Context,
    private val database:LiveManagerDatabase,
    private val journal:JournalRepository,
    private val hasPersistedTreePermission: (Uri) -> Boolean = { uri ->
        context.contentResolver.persistedUriPermissions.any {
            it.uri == uri && it.isReadPermission && it.isWritePermission
        }
    }
) {
    fun sync(treeUri:Uri):MarkdownSyncResult {
        require(hasPersistedTreePermission(treeUri)) { "انتهت صلاحية الوصول إلى المجلد. أعد اختياره من داخل التطبيق." }
        val root=DocumentFile.fromTreeUri(context,treeUri) ?: error("تعذر فتح مجلد Markdown")
        // Some SAF providers report canRead=false on the synthetic tree root even when
        // granted child-document access; actual reads below remain guarded by ContentResolver.
        require(root.isDirectory && root.canWrite()) { "المجلد لا يسمح بإنشاء الملفات أو تعديلها" }
        val db=database.writableDatabase
        var exported=0;var imported=0;var updated=0
        val conflicts=mutableListOf<String>();val missing=mutableListOf<String>()
        val mappedUris=mutableSetOf<String>()
        val entries=journal.search("")
        entries.forEach { entry ->
            val record=db.query("journal_sync_files",arrayOf("document_uri","base_hash"),"entry_id=?",arrayOf(entry.id),null,null,null).use { c ->
                if(c.moveToFirst()) c.getString(0) to c.getString(1) else null
            }
            val local=encode(entry.title,entry.markdown);val localHash=hash(local)
            if(record==null) {
                val name=fileName(entry.id)
                val existing=root.findFile(name)
                if(existing!=null) { conflicts+=name; mappedUris+=existing.uri.toString(); return@forEach }
                val doc=root.createFile("text/markdown",name) ?: run { conflicts+=name; return@forEach }
                if(write(doc,local)) { saveRecord(entry.id,doc.uri.toString(),localHash);mappedUris+=doc.uri.toString();exported++ }
                else conflicts+=name
                return@forEach
            }
            val (uriText,baseHash)=record
            mappedUris+=uriText
            val doc=DocumentFile.fromSingleUri(context,Uri.parse(uriText))
            if(doc==null || !doc.exists()) { missing+=fileName(entry.id);return@forEach }
            val remote=runCatching { read(doc) }.getOrElse { conflicts+=doc.name.orEmpty();return@forEach }
            val remoteHash=hash(remote)
            when (decideMarkdownSync(localHash,remoteHash,baseHash)) {
                MarkdownSyncDecision.UNCHANGED -> saveRecord(entry.id,uriText,localHash)
                MarkdownSyncDecision.IMPORT_EXTERNAL -> {
                    val parsed=decode(remote,entry.title)
                    journal.save(parsed.first,parsed.second,entry.id,entry.projectId,entry.taskTemplateId,entry.dailyTaskId)
                    saveRecord(entry.id,uriText,remoteHash);updated++
                }
                MarkdownSyncDecision.EXPORT_LOCAL -> {
                    if(write(doc,local)) { saveRecord(entry.id,uriText,localHash);exported++ } else conflicts+=doc.name.orEmpty()
                }
                MarkdownSyncDecision.CONFLICT -> conflicts+=doc.name.orEmpty()
            }
        }
        // Import new Markdown files in the selected folder; app-owned files without a
        // baseline are treated as conflicts rather than guessed or overwritten.
        root.listFiles().filter { it.isFile && it.name?.endsWith(".md",true)==true && it.uri.toString() !in mappedUris }.forEach { doc ->
            val name=doc.name.orEmpty()
            if(name.startsWith("live-manager-")) { conflicts+=name;return@forEach }
            val text=runCatching { read(doc) }.getOrNull() ?: run { conflicts+=name;return@forEach }
            val parsed=decode(text,name.removeSuffix(".md").ifBlank { "تدوينة مستوردة" })
            val id=runCatching { journal.save(parsed.first,parsed.second) }.getOrNull()
            if(id==null) conflicts+=name else { saveRecord(id,doc.uri.toString(),hash(text));mappedUris+=doc.uri.toString();imported++ }
        }
        return MarkdownSyncResult(exported,imported,updated,conflicts,missing)
    }

    private fun encode(title:String,body:String):String="# "+title.trim()+"\n\n"+body
    private fun decode(text:String,fallback:String):Pair<String,String> {
        val normalized=text.removePrefix("\uFEFF").replace("\r\n","\n")
        if(normalized.startsWith("# ")) {
            val end=normalized.indexOf('\n')
            if(end<0)return normalized.removePrefix("# ").trim() to ""
            return normalized.substring(2,end).trim().ifBlank { fallback } to normalized.substring(end+1).trimStart('\n')
        }
        return fallback to normalized
    }
    private fun fileName(id:String)="live-manager-"+id+".md"
    private fun read(file:DocumentFile):String=context.contentResolver.openInputStream(file.uri)?.bufferedReader(Charsets.UTF_8)?.use{it.readText()} ?: error("تعذر قراءة الملف")
    private fun write(file:DocumentFile,text:String):Boolean=runCatching {
        context.contentResolver.openOutputStream(file.uri,"wt")?.use{it.write(text.toByteArray(Charsets.UTF_8))} ?: error("تعذر الكتابة")
        true
    }.getOrDefault(false)
    private fun hash(text:String):String=MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8)).joinToString(""){"%02x".format(it)}
    private fun saveRecord(entryId:String,uri:String,baseHash:String) {
        database.writableDatabase.insertWithOnConflict("journal_sync_files",null,ContentValues().apply{
            put("entry_id",entryId);put("document_uri",uri);put("base_hash",baseHash);put("updated_at",java.time.Instant.now().toString())
        },android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)
    }
}
