package com.livemanager.app

import android.content.ContentValues
import java.time.LocalDate
import java.util.UUID

class ProjectPlanningRepository(private val helper: LiveManagerDatabase) {
    fun savePlan(projectId: String, goal: String, reason: String, outcome: String, resources: String, metric: String, blockers: String, solutions: String, reviewDate: String?, targetDate: String?): String {
        val db = helper.writableDatabase
        reviewDate?.takeIf(String::isNotBlank)?.let { LocalDate.parse(it) }; targetDate?.takeIf(String::isNotBlank)?.let { LocalDate.parse(it) }
        val existing = db.rawQuery("SELECT id FROM project_plans WHERE project_id=?", arrayOf(projectId)).use { if (it.moveToFirst()) it.getString(0) else null }
        val id = existing ?: UUID.randomUUID().toString()
        val cleanReview = reviewDate?.trim()?.takeIf(String::isNotEmpty)
        val cleanTarget = targetDate?.trim()?.takeIf(String::isNotEmpty)
        val values = ContentValues().apply { put("id", id); put("project_id", projectId); put("goal", goal.trim()); put("reason", reason.trim()); put("verifiable_outcome", outcome.trim()); put("resources", resources.trim()); put("progress_metric", metric.trim()); put("blockers", blockers.trim()); put("solutions", solutions.trim()); put("review_date", cleanReview); put("target_date", cleanTarget); put("updated_at", java.time.Instant.now().toString()) }
        if (existing == null) db.insertOrThrow("project_plans", null, values)
        else check(db.update("project_plans", values, "id=?", arrayOf(id)) == 1)
        return id
    }
    fun listPlans(): List<ProjectPlanSummary> {
        val result = mutableListOf<ProjectPlanSummary>()
        helper.readableDatabase.rawQuery("SELECT p.id,p.project_id,pr.name,p.goal,p.status FROM project_plans p JOIN projects pr ON pr.id=p.project_id ORDER BY pr.name COLLATE NOCASE", null).use { c -> while (c.moveToNext()) result += ProjectPlanSummary(c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4)) }
        return result
    }
    fun getPlan(id: String): ProjectPlan? = helper.readableDatabase.query("project_plans", arrayOf("id","project_id","goal","reason","verifiable_outcome","resources","progress_metric","blockers","solutions","review_date","target_date","status"), "id=?", arrayOf(id), null, null, null).use { c -> if (!c.moveToFirst()) null else ProjectPlan(c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getString(4),c.getString(5),c.getString(6),c.getString(7),c.getString(8),if(c.isNull(9)) null else c.getString(9),if(c.isNull(10)) null else c.getString(10),c.getString(11)) }
    fun addStage(planId: String, name: String, description: String = ""): String {
        val db=helper.writableDatabase; val order=db.rawQuery("SELECT COALESCE(MAX(sort_order),-1)+1 FROM plan_stages WHERE plan_id=?", arrayOf(planId)).use { it.moveToFirst(); it.getInt(0) }; val id=UUID.randomUUID().toString()
        db.insertOrThrow("plan_stages",null,ContentValues().apply { put("id",id); put("plan_id",planId); put("name",projectText(name)); put("description",description.trim()); put("sort_order",order) }); return id
    }
    fun listStages(planId: String): List<PlanStage> { val out=mutableListOf<PlanStage>(); helper.readableDatabase.query("plan_stages",arrayOf("id","name","description","status"),"plan_id=?",arrayOf(planId),null,null,"sort_order,id").use { c -> while(c.moveToNext()) out+=PlanStage(c.getString(0),c.getString(1),c.getString(2),c.getString(3)) }; return out }
    fun addStep(stageId: String,name: String,description: String="",minutes: Int?=null): String {
        require(minutes==null || minutes>=0); val db=helper.writableDatabase; val order=db.rawQuery("SELECT COALESCE(MAX(sort_order),-1)+1 FROM plan_steps WHERE stage_id=?",arrayOf(stageId)).use { it.moveToFirst();it.getInt(0) }; val id=UUID.randomUUID().toString()
        db.insertOrThrow("plan_steps",null,ContentValues().apply { put("id",id);put("stage_id",stageId);put("name",projectText(name));put("description",description.trim());if(minutes==null)putNull("estimated_minutes")else put("estimated_minutes",minutes);put("sort_order",order) });return id
    }
    fun listSteps(stageId: String): List<PlanStep> { val out=mutableListOf<PlanStep>(); helper.readableDatabase.query("plan_steps",arrayOf("id","stage_id","name","description","estimated_minutes","status","notes"),"stage_id=?",arrayOf(stageId),null,null,"sort_order,id").use { c -> while(c.moveToNext()) out+=PlanStep(c.getString(0),c.getString(1),c.getString(2),c.getString(3),if(c.isNull(4))null else c.getInt(4),c.getString(5),c.getString(6)) };return out }
    fun updateStep(stepId:String,name:String,description:String,minutes:Int?,notes:String):Boolean {
        require(minutes==null||minutes>=0)
        return helper.writableDatabase.update("plan_steps",ContentValues().apply{put("name",projectText(name));put("description",description.trim());if(minutes==null)putNull("estimated_minutes")else put("estimated_minutes",minutes);put("notes",notes.trim())},"id=?",arrayOf(stepId))==1
    }
    fun progressPercent(planId:String):Int = helper.readableDatabase.rawQuery("SELECT COUNT(*),COALESCE(SUM(CASE WHEN s.status='completed' THEN 1 ELSE 0 END),0) FROM plan_steps s JOIN plan_stages st ON st.id=s.stage_id WHERE st.plan_id=?",arrayOf(planId)).use{if(it.moveToFirst()&&it.getInt(0)>0)(it.getInt(1)*100)/it.getInt(0)else 0}
    fun setDailyLimits(maxSteps:Int,maxMinutes:Int) { require(maxSteps>0&&maxMinutes>0);val db=helper.writableDatabase;listOf("project_daily_max_steps" to maxSteps,"project_daily_max_minutes" to maxMinutes).forEach{(k,v)->db.insertWithOnConflict("app_settings",null,ContentValues().apply{put("key",k);put("value",v.toString())},android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)} }
    fun suggestNextStep(planId:String,day:String):PlanStep? {
        LocalDate.parse(day);val db=helper.readableDatabase;val maxSteps=setting(db,"project_daily_max_steps",3);val maxMinutes=setting(db,"project_daily_max_minutes",90);var count=0;var minutes=0
        db.rawQuery("SELECT COALESCE(s.estimated_minutes,0) FROM daily_tasks d JOIN plan_steps s ON s.id=d.plan_step_id WHERE d.day=?",arrayOf(day)).use{c->while(c.moveToNext()){count++;minutes+=c.getInt(0)}}
        if(count>=maxSteps||minutes>=maxMinutes)return null
        for(stage in listStages(planId))for(step in listSteps(stage.id)){if(step.status=="completed"||step.status=="skipped")continue;val scheduled=db.rawQuery("SELECT 1 FROM daily_tasks WHERE plan_step_id=? AND day=? LIMIT 1",arrayOf(step.id,day)).use{it.moveToFirst()};if(!scheduled&&minutes+(step.estimatedMinutes?:0)<=maxMinutes)return step};return null
    }
    /** Suggestions are separate from scheduling; this method is called after the user chooses the step. */
    fun addStepToDay(stepId:String,day:String):String {
        LocalDate.parse(day);val db=helper.writableDatabase
        val existing=db.rawQuery("SELECT id FROM daily_tasks WHERE plan_step_id=? AND day=? LIMIT 1",arrayOf(stepId,day)).use{if(it.moveToFirst())it.getString(0)else null}
        if(existing!=null)return existing
        val row=db.rawQuery("SELECT s.name,s.description,pr.id FROM plan_steps s JOIN plan_stages st ON st.id=s.stage_id JOIN project_plans p ON p.id=st.plan_id JOIN projects pr ON pr.id=p.project_id WHERE s.id=?",arrayOf(stepId)).use{c->require(c.moveToFirst()){"خطوة الخطة غير موجودة"};arrayOf(c.getString(0),c.getString(1),c.getString(2))}
        val id=UUID.randomUUID().toString();val order=db.rawQuery("SELECT COALESCE(MAX(sort_order),-1)+1 FROM daily_tasks WHERE day=?",arrayOf(day)).use{it.moveToFirst();it.getInt(0)}
        db.insertOrThrow("daily_tasks",null,ContentValues().apply{put("id",id);put("project_id",row[2]);put("day",day);put("name_snapshot",row[0]);put("description_snapshot",row[1]);put("tracking_type","boolean");put("plan_step_id",stepId);put("sort_order",order)});return id
    }
    fun markStep(stepId:String,status:String):Boolean {
        require(status in setOf("pending","in_progress","completed","skipped"))
        val db=helper.writableDatabase
        db.beginTransaction()
        try {
            val changed=db.update("plan_steps",ContentValues().apply{put("status",status)},"id=?",arrayOf(stepId))==1
            if(!changed)return false
            // Keep every daily copy linked to this plan step consistent with an
            // explicit plan-level status change. DailyTaskRepository.setStatus()
            // performs the reverse aggregation when a daily copy is changed.
            db.update("daily_tasks",ContentValues().apply{put("status",status)},"plan_step_id=?",arrayOf(stepId))
            db.setTransactionSuccessful()
            return true
        } finally { db.endTransaction() }
    }
    private fun setting(db:android.database.sqlite.SQLiteDatabase,key:String,default:Int):Int=db.rawQuery("SELECT value FROM app_settings WHERE key=?",arrayOf(key)).use{if(it.moveToFirst())it.getString(0).toIntOrNull()?:default else default}
}

data class ProjectPlanSummary(val id:String,val projectId:String,val projectName:String,val goal:String,val status:String)
data class ProjectPlan(val id:String,val projectId:String,val goal:String,val reason:String,val outcome:String,val resources:String,val metric:String,val blockers:String,val solutions:String,val reviewDate:String?,val targetDate:String?,val status:String)
data class PlanStage(val id:String,val name:String,val description:String,val status:String)
data class PlanStep(val id:String,val stageId:String,val name:String,val description:String,val estimatedMinutes:Int?,val status:String,val notes:String)

class JournalRepository(private val helper:LiveManagerDatabase) {
    fun save(title:String,body:String,id:String?=null,projectId:String?=null,taskTemplateId:String?=null,dailyTaskId:String?=null):String {
        val entryId=id?:UUID.randomUUID().toString();val values=ContentValues().apply{put("id",entryId);put("title",projectText(title));put("body_markdown",body);put("updated_at",java.time.Instant.now().toString());put("project_id",projectId);put("task_template_id",taskTemplateId);put("daily_task_id",dailyTaskId)}
        if(id==null)helper.writableDatabase.insertOrThrow("journal_entries",null,values)else check(helper.writableDatabase.update("journal_entries",values,"id=?",arrayOf(id))==1){"التدوينة غير موجودة"};return entryId
    }
    fun search(query:String,fromDay:String?=null,throughDay:String?=null):List<JournalEntry>{
        val out=mutableListOf<JournalEntry>();val q=query.trim();val pat="%$q%"
        helper.readableDatabase.rawQuery("SELECT id,title,body_markdown,entry_date,project_id,task_template_id,daily_task_id FROM journal_entries WHERE (?='' OR title LIKE ? OR body_markdown LIKE ?) AND (? IS NULL OR entry_date>=?) AND (? IS NULL OR entry_date<=?) ORDER BY entry_date DESC,updated_at DESC",
            arrayOf(q,pat,pat,fromDay,fromDay,throughDay,throughDay)).use{c->while(c.moveToNext())out+=JournalEntry(c.getString(0),c.getString(1),c.getString(2),c.getString(3),if(c.isNull(4))null else c.getString(4),if(c.isNull(5))null else c.getString(5),if(c.isNull(6))null else c.getString(6))}
        return out
    }
    fun get(id:String):JournalEntry?=search("").firstOrNull{it.id==id}
    fun delete(id:String):Boolean=helper.writableDatabase.delete("journal_entries","id=?",arrayOf(id))==1
    fun saveTemplate(name:String,body:String,id:String?=null):String{val tid=id?:UUID.randomUUID().toString();val v=ContentValues().apply{put("id",tid);put("name",projectText(name));put("body_markdown",body);put("updated_at",java.time.Instant.now().toString())};if(id==null)helper.writableDatabase.insertOrThrow("journal_templates",null,v)else check(helper.writableDatabase.update("journal_templates",v,"id=?",arrayOf(id))==1);return tid}
    fun listTemplates():List<JournalTemplate>{val out=mutableListOf<JournalTemplate>();helper.readableDatabase.query("journal_templates",arrayOf("id","name","body_markdown"),null,null,null,null,"name COLLATE NOCASE").use{c->while(c.moveToNext())out+=JournalTemplate(c.getString(0),c.getString(1),c.getString(2))};return out}
    fun deleteTemplate(id:String):Boolean=helper.writableDatabase.delete("journal_templates","id=?",arrayOf(id))==1
}
data class JournalEntry(val id:String,val title:String,val markdown:String,val date:String,val projectId:String?,val taskTemplateId:String?,val dailyTaskId:String?)
data class JournalTemplate(val id:String,val name:String,val markdown:String)
private fun projectText(value:String):String=value.trim().also{require(it.isNotEmpty()){"هذا الحقل مطلوب"}}
