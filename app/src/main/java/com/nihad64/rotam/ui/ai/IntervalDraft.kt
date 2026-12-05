package com.nihad64.rotam.ui.ai

import com.nihad64.rotam.data.model.Plan
import com.nihad64.rotam.domain.search.PlanSearch
import com.nihad64.rotam.domain.usecase.ReminderPolicy
import java.time.LocalDateTime

internal object IntervalDraft {
    private val numbers=mapOf("bir" to 1,"iki" to 2,"uc" to 3,"birer" to 1,"ikiser" to 2,"ucer" to 3)
    private val request=Regex("""(?:bir )?(?:sirasiyla )?(birer|ikiser|ucer|bir|iki|uc|\d{1,3}) (dk|dakika|saat)(?: arayla| aralikla| sonra(?:larina)?)?(?: (bitecek|vitecek|baslayacak) sekilde)? (\d{1,2}|bir|iki|uc)(?: tane| adet)? plan (?:kur|olustur|ekle)[.!]?""")

    fun parse(message:String, now:LocalDateTime):AiReply? {
        val match=request.matchEntire(PlanSearch.normalize(message).trim()) ?: return null
        val (step,unit,action,count)=match.destructured
        val size=numbers[count] ?: count.toIntOrNull() ?: return null
        val minutes=(numbers[step] ?: step.toIntOrNull() ?: return null) * if(unit=="saat")60 else 1
        if(size !in 1..20 || minutes<=0)return null
        val drafts=(1..size).map { index ->
            val at=now.plusMinutes(minutes.toLong()*index).withSecond(0).withNano(0)
            val time=at.toLocalTime().toString()
            val deadline=action in setOf("bitecek","vitecek")
            val p=Plan(title="Plan $index",date=at.toLocalDate().toString(),startTime=if(deadline)null else time,endTime=if(deadline)time else null)
            PlanSuggestion(ReminderPolicy.withMode(p,ReminderPolicy.Mode.AUTO))
        }
        return AiReply("$size plan hazır. Başlıkları ve saatleri kaydetmeden önce düzenleyebilirsin.",drafts)
    }
}
