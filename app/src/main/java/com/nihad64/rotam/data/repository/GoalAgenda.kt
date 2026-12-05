package com.nihad64.rotam.data.repository

import com.nihad64.rotam.data.db.AppDatabase
import com.nihad64.rotam.data.model.Goal
import com.nihad64.rotam.data.model.Plan
import com.nihad64.rotam.domain.usecase.ReminderPolicy
import java.time.LocalDate
import java.util.UUID
import org.json.JSONObject

/** Materialized agenda entries share the normal plan reminder, focus and undo flows. */
internal object GoalAgenda {
    fun marksCalendar(plan: Plan) = !plan.isDeleted && plan.seriesId == 0L && !entry(plan)

    fun entry(plan: Plan): Boolean {
        val marker = JSONObject(plan.extraData).optString("goalEntry")
        return marker == plan.uid || marker == plan.date
    }

    private fun shift(anchor: LocalDate, period: String, n: Long) = when (period) {
        "daily" -> anchor.plusDays(n)
        "weekly" -> anchor.plusWeeks(n)
        "monthly" -> anchor.plusMonths(n)
        else -> anchor.plusYears(n)
    }

    fun periodEnd(goal: Goal, day: LocalDate): LocalDate {
        if (goal.period == "daily") return day
        val anchor = LocalDate.parse(goal.dueDate)
        if (!day.isAfter(anchor)) return anchor
        val unit = when (goal.period) {
            "weekly" -> java.time.temporal.ChronoUnit.WEEKS
            "monthly" -> java.time.temporal.ChronoUnit.MONTHS
            else -> java.time.temporal.ChronoUnit.YEARS
        }
        val elapsed = unit.between(anchor,day)
        val candidate = shift(anchor,goal.period,elapsed)
        return if (candidate < day) shift(anchor,goal.period,elapsed + 1) else candidate
    }

    fun progress(goal: Goal, plans: List<Plan>, today: LocalDate): Int {
        val end = periodEnd(goal,today)
        val first = shift(end,goal.period,-1).plusDays(1).toString()
        val manual = if (goal.dueDate == end.toString()) goal.currentCount else 0
        val completed = plans.filter { it.goalId == goal.id && !it.isDeleted && it.isCompleted && it.date >= first && it.date <= today.toString() }
        return if (completed.any(::entry)) goal.targetCount else (manual + completed.size).coerceAtMost(goal.targetCount)
    }

    suspend fun ensure(db: AppDatabase, today: LocalDate, through: LocalDate) {
        val end = minOf(through, today.plusDays(14))
        if (end < today) return
        val goals = db.goalDao().all()
        if (goals.isEmpty()) return
        val dao = db.planDao()
        val earliest = goals.minOf { shift(periodEnd(it,today),it.period,-1).plusDays(1) }
        val rows = dao.range(minOf(earliest,today).toString(), end.toString()).groupBy { it.goalId }
        for (goal in goals) {
            if (GoalTracking.mode(goal)!="legacy" || GoalTracking.state(goal)!="active") continue
            val linked = rows[goal.id].orEmpty().filterNot(::entry)
            for (day in generateSequence(today) { it.plusDays(1) }.takeWhile { it <= end }) {
                val date = day.toString()
                val uid = UUID.nameUUIDFromBytes("rotam-goal/${goal.uid}/$date".toByteArray()).toString()
                val existing = dao.byUid(uid)
                val scheduled = day == periodEnd(goal,day)
                val covered = linked.any { it.date <= date && (it.endDate ?: it.date) >= date }
                val manualDone = scheduled && progress(goal,linked,day) >= goal.targetCount
                val visible = scheduled && !covered && !manualDone
                if (existing == null && visible) {
                    val plan = Plan(uid = uid, title = goal.title, category = goal.category, date = date,
                        goalId = goal.id, extraData = JSONObject().put("goalEntry", uid).toString())
                    dao.insert(ReminderPolicy.withMode(plan, ReminderPolicy.Mode.AUTO))
                } else if (existing != null && !existing.isCompleted && !existing.isSkipped && existing.date == date) {
                    val meta = JSONObject(existing.extraData)
                    if (!visible && !existing.isDeleted) {
                        dao.update(existing.copy(isDeleted = true, extraData = meta.put("agendaHidden", true).toString()))
                    } else if (visible && existing.isDeleted && meta.optBoolean("agendaHidden")) {
                        meta.remove("agendaHidden")
                        dao.update(existing.copy(isDeleted = false, extraData = meta.toString()))
                    }
                }
            }
        }
    }
}
