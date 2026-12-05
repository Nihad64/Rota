package com.nihad64.rotam.ui.ai
import com.google.firebase.ai.type.Schema
import com.nihad64.rotam.data.model.Category

internal object AiOutputSchema {
 val reply:Schema get(){
  val plan=Schema.obj(mapOf(
   "planId" to Schema.long(nullable=true),"title" to Schema.string(),"category" to Schema.string(description="Planın anlamına uygun tek Türkçe kelime; kategori listesiyle sınırlı değil."),"date" to Schema.string(),
   "outcome" to Schema.enumeration(listOf("UNKNOWN","COMPLETED"),description="Yapılmış yeni işte COMPLETED, yapılacak işte UNKNOWN. Mevcut kayıt durumunu değiştirme."),
   "startTime" to Schema.string(nullable=true),"endTime" to Schema.string(nullable=true),"endDate" to Schema.string(nullable=true),
   "deadlineDate" to Schema.string(nullable=true),"routineTimes" to Schema.array(Schema.string()),
   "note" to Schema.string(),"subtasks" to Schema.array(Schema.string()),"repeatType" to Schema.string(),"repeatDays" to Schema.string(),"repeatEvery" to Schema.integer(),"repeatUntil" to Schema.string(nullable=true)
  ),optionalProperties=listOf("deadlineDate","routineTimes","planId","note","subtasks","repeatType","repeatDays","repeatEvery","repeatUntil"))
  return Schema.obj(mapOf("reply" to Schema.string(),"plans" to Schema.array(plan),"remember" to Schema.array(Schema.obj(mapOf("text" to Schema.string(),"replaceUid" to Schema.string(nullable=true)))),"order" to Schema.array(Schema.long())))
 }
}

internal val goalDraftSchema:Schema get(){
 val goal=Schema.obj(mapOf("id" to Schema.string(),"parentId" to Schema.string(nullable=true),"title" to Schema.string(),"mode" to Schema.enumeration(listOf("steps","amount","regular")),"target" to Schema.integer(),"unit" to Schema.string(),"period" to Schema.enumeration(listOf("daily","weekly","monthly","yearly")),"deadline" to Schema.string(nullable=true),"reason" to Schema.string(),"current" to Schema.integer(),"dailyTarget" to Schema.integer(),"category" to Schema.string()),optionalProperties=listOf("current","dailyTarget","category"))
 val step=Schema.obj(mapOf("id" to Schema.string(),"goalId" to Schema.string(),"title" to Schema.string(),"minutes" to Schema.integer(),"criterion" to Schema.boolean(),"dependsOn" to Schema.array(Schema.string())))
 val routine=Schema.obj(mapOf("id" to Schema.string(),"goalIds" to Schema.array(Schema.string()),"title" to Schema.string(),"repeatType" to Schema.enumeration(listOf("daily","weekdays","weekly","custom")),"repeatDays" to Schema.string(),"target" to Schema.integer(),"unit" to Schema.string()))
 return Schema.obj(mapOf("reply" to Schema.string(),"question" to Schema.string(),"goals" to Schema.array(goal),"steps" to Schema.array(step),"routines" to Schema.array(routine)))
}
