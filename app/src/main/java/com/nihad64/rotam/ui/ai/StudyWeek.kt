package com.nihad64.rotam.ui.ai

import com.nihad64.rotam.data.model.Plan
import com.nihad64.rotam.domain.usecase.ReminderPolicy
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import org.json.JSONObject

/** A fully specified daily study block needs no network inference. Delegate free-form answers to Gemini. */
internal object StudyWeek {
    private val daily = Regex("""^([\p{L}][\p{L} '-]{0,50}?)[,;:.]?\s+(?:her gün|günde)\s+(\d{1,3})\s*(dakika|dk|saat)[.!]?$""", RegexOption.IGNORE_CASE)

    fun draft(answer: String, start: LocalDate): AiReply? {
        val match = daily.matchEntire(answer.trim()) ?: return null
        val (subject, amount, unit) = match.destructured
        // Requests containing constraints or multiple actions need semantic interpretation.
        if (subject.split(' ').size > 4 || subject.contains(" hariç",true)) return null
        val minutes = amount.toInt() * if (unit.equals("saat",true)) 60 else 1
        if (minutes !in 1..1440) return null
        val end = start.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
        val plan = Plan(title="$subject · $minutes dk", category="ogrenme", date=start.toString(),
            repeatType=if (end==start) "none" else "daily", repeatUntil=if (end==start) null else end.toString(),
            extraData=JSONObject().put("note","Çalışma süresi: $minutes dakika.").toString())
        return AiReply(draftAnnouncement,listOf(PlanSuggestion(ReminderPolicy.withMode(plan,ReminderPolicy.Mode.AUTO))))
    }
}
