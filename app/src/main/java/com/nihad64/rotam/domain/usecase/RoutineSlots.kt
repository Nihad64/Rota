package com.nihad64.rotam.domain.usecase
import com.nihad64.rotam.data.model.Plan
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalTime
object RoutineSlots {
 fun times(p:Plan):List<String>{val a=JSONObject(p.extraData).optJSONArray("routineTimes")?:return emptyList();return (0 until a.length()).map{LocalTime.parse(a.getString(it)).toString()}.distinct().sorted()}
 fun checked(p:Plan,time:String)=JSONObject(p.extraData).optJSONObject("routineChecks")?.optBoolean(time)==true
 fun change(p:Plan,time:String,done:Boolean):Plan {
  val times=times(p);require(time in times)
  val m=JSONObject(p.extraData);val checks=m.optJSONObject("routineChecks")?:JSONObject();checks.put(time,done);m.put("routineChecks",checks)
  val count=times.count{checks.optBoolean(it)};m.put("outcome",if(count==times.size)"COMPLETED"else if(count>0)"PARTIAL"else"UNKNOWN")
  m.put("completedAmount",count).put("targetAmount",times.size)
  return p.copy(extraData=m.toString(),isCompleted=count==times.size,isSkipped=false)
 }
}
