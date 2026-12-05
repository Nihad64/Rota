import FirebaseAILogic

/// Require an explicit outcome in every draft, rather than trusting prose about completion.
enum AiOutputSchema {
 static var reply:Schema {
  let plan=Schema.object(properties:[
   "planId":.string(nullable:true),"title":.string(),"category":.string(description:"Planın anlamına uygun tek Türkçe kelime; kategori listesiyle sınırlı değil."),"date":.string(),
   "outcome":.enumeration(values:["UNKNOWN","COMPLETED"],description:"Yapılmış yeni işte COMPLETED, yapılacak işte UNKNOWN. Mevcut kayıt durumunu değiştirme."),
   "startTime":.string(nullable:true),"endTime":.string(nullable:true),"endDate":.string(nullable:true),
   "deadlineDate":.string(nullable:true),"routineTimes":.array(items:.string()),
   "note":.string(),"subtasks":.array(items:.string()),"repeatType":.string(),"repeatDays":.string(),"repeatEvery":.integer(),"repeatUntil":.string(nullable:true)
  ],optionalProperties:["deadlineDate","routineTimes","planId","note","subtasks","repeatType","repeatDays","repeatEvery","repeatUntil"])
  return .object(properties:["reply":.string(),"plans":.array(items:plan),"remember":.array(items:.object(properties:["text":.string(),"replaceUid":.string(nullable:true)])),"order":.array(items:.string())],propertyOrdering:["reply","plans","remember","order"])
 }
}

extension AiOutputSchema {
 static var goalDraft:Schema{
  let goal=Schema.object(properties:["id":.string(),"parentId":.string(nullable:true),"title":.string(),"mode":.enumeration(values:["steps","amount","regular"]),"target":.integer(),"unit":.string(),"period":.enumeration(values:["daily","weekly","monthly","yearly"]),"deadline":.string(nullable:true),"reason":.string(),"current":.integer(),"dailyTarget":.integer(),"category":.string()],optionalProperties:["current","dailyTarget","category"])
  let step=Schema.object(properties:["id":.string(),"goalId":.string(),"title":.string(),"minutes":.integer(),"criterion":.boolean(),"dependsOn":.array(items:.string())])
  let routine=Schema.object(properties:["id":.string(),"goalIds":.array(items:.string()),"title":.string(),"repeatType":.enumeration(values:["daily","weekdays","weekly","custom"]),"repeatDays":.string(),"target":.integer(),"unit":.string()])
  return .object(properties:["reply":.string(),"question":.string(),"goals":.array(items:goal),"steps":.array(items:step),"routines":.array(items:routine)],propertyOrdering:["reply","question","goals","steps","routines"])
 }
}
