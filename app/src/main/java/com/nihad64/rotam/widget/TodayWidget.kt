package com.nihad64.rotam.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import com.nihad64.rotam.*
import com.nihad64.rotam.data.model.Plan
import com.nihad64.rotam.domain.usecase.PlanTime
import kotlinx.coroutines.*
import java.time.LocalDate
import java.time.LocalDateTime

/** Keep the old provider identity so installed medium widgets survive updates. */
open class TodayWidget:AppWidgetProvider() {
 override fun onUpdate(context:Context,manager:AppWidgetManager,ids:IntArray) {}
 override fun onAppWidgetOptionsChanged(context:Context,manager:AppWidgetManager,id:Int,options:Bundle){}
 override fun onReceive(context:Context,intent:Intent) {
  super.onReceive(context,intent)
  if(intent.action!=Done&&intent.action?.startsWith("android.appwidget.")!=true)return
  val pending=goAsync()
  CoroutineScope(SupervisorJob()+Dispatchers.IO).launch {
   try {
    val c=RotamApp.container;c.initialize()
    val p=c.planRepo.byId(intent.getLongExtra("planId",-1))
    // Stale widgets must never complete a different record after restoring a backup.
    if(com.nihad64.rotam.security.DatasetAccess.allowed(context)&&p!=null&&p.uid==intent.getStringExtra("planUid")&&!p.isDeleted&&!p.isCompleted&&!p.isSkipped)c.completePlan(p,true)
    updateAll(context)
   }catch(e:CancellationException){throw e}catch(e:Exception){android.util.Log.e("RotamWidget","Widget action failed: ${e.javaClass.simpleName}")}
   finally {pending.finish()}
  }
 }
 companion object {
  private val monthDots=intArrayOf(R.id.month_dot_0,R.id.month_dot_1,R.id.month_dot_2,R.id.month_dot_3,R.id.month_dot_4,R.id.month_dot_5,R.id.month_dot_6)
  private const val Done="com.rota.app.WIDGET_DONE"
  fun refresh(context:Context){CoroutineScope(SupervisorJob()+Dispatchers.IO).launch{try{updateAll(context)}catch(e:CancellationException){throw e}catch(e:Exception){android.util.Log.e("RotamWidget","Widget refresh failed: ${e.javaClass.simpleName}")}}}
  suspend fun updateAll(context:Context) {
   val manager=AppWidgetManager.getInstance(context)
   val groups=listOf(TodayWidget::class.java to R.layout.widget_today,SmallTodayWidget::class.java to R.layout.widget_small,LargeTodayWidget::class.java to R.layout.widget_large)
   val installed=groups.map{(provider,layout)->manager.getAppWidgetIds(ComponentName(context,provider)) to layout}
   if(installed.all{it.first.isEmpty()})return
   val c=RotamApp.container;c.initialize();c.planRepo.range(LocalDate.now(),LocalDate.now().plusDays(1))
   val all=if(com.nihad64.rotam.security.DatasetAccess.allowed(context))c.planRepo.visiblePlans(c.db.planDao().all())else emptyList();val snapshot=WidgetSnapshot.build(all,LocalDateTime.now())

   fun open(action:String,p:Plan?=null,date:LocalDate?=null)=PendingIntent.getActivity(context,0,Intent(context,MainActivity::class.java)
    .setData(Uri.parse("rotam://widget/$action/${date?.toString()?:p?.uid?:"home"}"))
    .putExtra("widgetDate",date?.toString()).putExtra("planId",p?.id?:0).putExtra("planUid",p?.uid).putExtra("newPlan",action=="new"),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
   fun done(p:Plan)=PendingIntent.getBroadcast(context,0,Intent(context,TodayWidget::class.java).setAction(Done)
    .setData(Uri.parse("rotam://widget/done/${p.uid}")).putExtra("planId",p.id).putExtra("planUid",p.uid),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
   val next=snapshot.pending.firstOrNull()
   val now = LocalDateTime.now()
   val today = now.toLocalDate()
   val upcoming = all.asSequence().filter { !it.isDeleted && !it.isCompleted && !it.isSkipped && it.date >= today.toString() }
    .filter { (PlanTime.end(it) ?: PlanTime.start(it))?.isBefore(now) != true }
    .minWithOrNull(compareBy<Plan> { it.date }.thenBy { it.startTime ?: it.endTime ?: "24:00" })
   val whenLabel = upcoming?.let { plan ->
    val day = LocalDate.parse(plan.date)
    val label = when (day) {
     today -> "Bugün"
     today.plusDays(1) -> "Yarın"
     else -> com.nihad64.rotam.ui.TrFormat.dayMonth(day)
    }
    listOfNotNull(label, plan.startTime ?: plan.endTime).joinToString(" · ")
   }
   val agendaClick = upcoming?.let { open("open", it) } ?: open("calendar", date = today)
   for((ids,layout)in installed)for(id in ids) {
    val views=RemoteViews(context.packageName,layout)
    val appearance=context.getSharedPreferences("appearance",0)
    val night=when(appearance.getString("mode",null)){"system"->context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK==android.content.res.Configuration.UI_MODE_NIGHT_YES;"dark"->true;"light"->false;else->appearance.getBoolean("night",false)}
    val ink=if(night)0xFFF5F5F7.toInt() else 0xFF1D1D1F.toInt()
    val muted=if(night)0xFFC5BEC3.toInt() else 0xFF62545A.toInt()
    val accent=if(night)0xFFFFAE80.toInt() else 0xFF98462D.toInt()
    val root=when(layout){R.layout.widget_large->R.id.month_widget;R.layout.widget_today->R.id.week_root;else->R.id.small_widget}
    views.setInt(root,"setBackgroundResource",if(night)R.drawable.widget_background else R.drawable.widget_day_background)
    val highlight = if (night) R.drawable.widget_week_square_dark else R.drawable.widget_week_square_light
    if (layout == R.layout.widget_today || layout == R.layout.widget_large) {
     views.setTextViewText(R.id.agenda_when, whenLabel ?: "Sıradaki")
     views.setTextColor(R.id.agenda_when, accent)
     views.setTextViewText(R.id.agenda_title, upcoming?.title ?: "Bekleyen plan yok")
     views.setTextColor(R.id.agenda_title, ink)
     views.setOnClickPendingIntent(R.id.agenda_inline, agendaClick)
    }
    if(layout == R.layout.widget_large) {
     val marked=all.filter(com.nihad64.rotam.data.repository.GoalAgenda::marksCalendar).groupingBy { it.date }.eachCount()
     val first=today.withDayOfMonth(1)
     val offset=first.dayOfWeek.value-1
     val locale=java.util.Locale.forLanguageTag("tr")
     views.setTextColor(R.id.widget_heading,ink)
     val month=today.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy",locale)).replaceFirstChar { it.titlecase(locale) }
     views.setTextViewText(R.id.widget_heading,month)
     views.removeAllViews(R.id.month_weeks)
     val cells=intArrayOf(R.id.weekday_0,R.id.weekday_1,R.id.weekday_2,R.id.weekday_3,R.id.weekday_4,R.id.weekday_5,R.id.weekday_6)
     val names=listOf("Pzt","Sal","Çar","Per","Cum","Cmt","Paz")
     for(week in -1 until (offset+today.lengthOfMonth()+6)/7) {
      val row=RemoteViews(context.packageName,R.layout.widget_week)
      for((col,cell) in cells.withIndex()){
       val day=week*7+col-offset+1
       val label=if(week<0)names[col] else if(day in 1..today.lengthOfMonth())day.toString() else ""
       val date = if (week >= 0 && label.isNotEmpty()) today.withDayOfMonth(day) else null
       val count = date?.let { marked[it.toString()] } ?: 0
       val isToday = date == today
       if (date != null) {
        row.setOnClickPendingIntent(cell, open("calendar", date = date))
        val prefix = if (isToday) "Bugün, " else ""
        row.setContentDescription(cell, "$prefix${com.nihad64.rotam.ui.TrFormat.full(date)}, $count ek plan")
       }
       val square = if (night) R.drawable.widget_month_square_dark else R.drawable.widget_month_square_light
       row.setInt(cell, "setBackgroundResource", if (isToday) square else 0)
       row.setTextViewText(monthDots[col], "●".repeat(count.coerceAtMost(3)))
       row.setTextColor(monthDots[col], if (isToday) ink else accent)
       row.setTextViewText(cell, label)
       row.setTextColor(cell, if (week < 0) muted else ink)
      }
      views.addView(R.id.month_weeks,row)
     }
     views.setOnClickPendingIntent(R.id.month_widget,open("calendar"))
     manager.updateAppWidget(id,views)
     continue
    }
    if(layout==R.layout.widget_today){
     views.setInt(R.id.week_root,"setBackgroundResource",if(night)R.drawable.widget_strip_background else R.drawable.widget_strip_day)
     val first=today.minusDays(today.dayOfWeek.value-1L)
     val last=first.plusDays(6)
     val week=all.filter{!it.isDeleted && it.date>=first.toString() && it.date<=last.toString()}
     val cells = intArrayOf(R.id.week_cell_0, R.id.week_cell_1, R.id.week_cell_2, R.id.week_cell_3, R.id.week_cell_4, R.id.week_cell_5, R.id.week_cell_6)
     val dates = intArrayOf(R.id.week_stat_0, R.id.week_stat_1, R.id.week_stat_2, R.id.week_stat_3, R.id.week_stat_4, R.id.week_stat_5, R.id.week_stat_6)
     val names = intArrayOf(R.id.week_name_0, R.id.week_name_1, R.id.week_name_2, R.id.week_name_3, R.id.week_name_4, R.id.week_name_5, R.id.week_name_6)
     val loads = intArrayOf(R.id.week_load_0, R.id.week_load_1, R.id.week_load_2, R.id.week_load_3, R.id.week_load_4, R.id.week_load_5, R.id.week_load_6)
     for ((index, cell) in cells.withIndex()) {
      val date = first.plusDays(index.toLong())
      val plans = week.filter { it.date == date.toString() }
      val completed = plans.count { it.isCompleted }
      val isToday = date == today
      views.setInt(cell, "setBackgroundResource", if (isToday) highlight else 0)
      views.setViewVisibility(names[index], View.VISIBLE)
      views.setViewVisibility(loads[index], View.VISIBLE)
      views.setTextColor(names[index], if (isToday) ink else muted)
      views.setTextViewText(dates[index], date.dayOfMonth.toString())
      views.setTextColor(dates[index], ink)
      views.setTextViewText(loads[index], "●".repeat(plans.size.coerceAtMost(3)))
      views.setTextColor(loads[index], if (isToday) ink else accent)
      val label = com.nihad64.rotam.ui.TrFormat.full(date)
      val status = if (isToday) "Bugün, " else ""
      views.setContentDescription(cell, "$status$label, ${plans.size} plan, $completed tamamlandı")
      views.setOnClickPendingIntent(cell, open("calendar", date = date))
     }
     views.setTextViewText(R.id.week_caption, whenLabel ?: "Haftanın özeti")
     views.setTextColor(R.id.week_caption,accent)
     views.setTextViewText(R.id.week_next_title,upcoming?.title ?: "${week.count{it.isCompleted}} / ${week.size} plan tamamlandı")
     views.setTextColor(R.id.week_next_title,ink)
     views.setOnClickPendingIntent(R.id.week_up_next,agendaClick)
     views.setOnClickPendingIntent(R.id.week_root,open("calendar",date=today))
     val compact = views.apply {
      setViewVisibility(R.id.week_up_next, View.GONE)
      setViewVisibility(R.id.agenda_inline, View.VISIBLE)
     }
     @Suppress("DEPRECATION")
     val expanded = compact.clone().apply {
      setViewVisibility(R.id.agenda_inline, View.GONE)
      setViewVisibility(R.id.week_up_next, View.VISIBLE)
     }
     @Suppress("DEPRECATION")
     val tall = expanded.clone().apply {
      val marker = if (night) R.drawable.widget_week_tall_dark else R.drawable.widget_week_tall_light
      setInt(cells[today.dayOfWeek.value - 1], "setBackgroundResource", marker)
     }
     // Some launchers give a single grid row only 36dp of content height.
     @Suppress("DEPRECATION")
     val short = compact.clone().apply {
      for (index in cells.indices) {
       setViewVisibility(names[index], View.GONE)
       setViewVisibility(loads[index], View.GONE)
       val isToday = first.plusDays(index.toLong()) == today
       val square = if (night) R.drawable.widget_mini_square_dark else R.drawable.widget_mini_square_light
       setInt(cells[index], "setBackgroundResource", if (isToday) square else 0)
      }
     }
     fun forHeight(height: Int) = when {
      height >= 145 -> tall
      height >= 86 -> expanded
      height >= 60 -> compact
      else -> short
     }
     val options = manager.getAppWidgetOptions(id)
     val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
     val maxHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
     val responsive = if (minHeight == maxHeight && minHeight > 0) {
      forHeight(minHeight)
     } else if (Build.VERSION.SDK_INT >= 31) {
      RemoteViews(mapOf(SizeF(180f, 32f) to short, SizeF(180f, 60f) to compact, SizeF(180f, 86f) to expanded, SizeF(180f, 145f) to tall))
     } else {
      RemoteViews(forHeight(minHeight), forHeight(maxHeight))
     }
     manager.updateAppWidget(id, responsive)
     continue
    }
    for(textId in listOf(R.id.widget_heading,R.id.widget_title))views.setTextColor(textId,ink)
    for(textId in listOf(R.id.widget_progress,R.id.widget_time))views.setTextColor(textId,muted)
    views.setTextColor(R.id.widget_add,accent);views.setTextColor(R.id.widget_awaiting,accent)
    views.setTextViewText(R.id.widget_heading,if(layout==R.layout.widget_small)"Sıradaki"else"Bugün")
    views.setTextViewText(R.id.widget_progress,"${snapshot.done} / ${snapshot.total} tamamlandı")
    views.setProgressBar(R.id.widget_bar,100,snapshot.progress,false)
    views.setTextViewText(R.id.widget_title,next?.title?:if(snapshot.total>0)"Bugün için bekleyen plan yok."else"Gününe yer aç.")
    views.setTextViewText(R.id.widget_time,next?.let{PlanTime.label(it)}?:"Yeni bir plan ekleyebilirsin.")
    views.setOnClickPendingIntent(R.id.widget_body,open("open",next))
    views.setOnClickPendingIntent(R.id.widget_add,open("new"))
    views.setContentDescription(R.id.widget_add,"AI ile plan ekle")
    views.setViewVisibility(R.id.widget_done,View.GONE)
    if(next!=null)views.setOnClickPendingIntent(R.id.widget_done,done(next))
    views.setTextViewText(R.id.widget_awaiting,"${snapshot.awaiting} plan yanıtını bekliyor")
    views.setViewVisibility(R.id.widget_awaiting,if(snapshot.awaiting>0)View.VISIBLE else View.GONE)
    views.setOnClickPendingIntent(R.id.widget_awaiting,open("review"))
    manager.updateAppWidget(id,views)
   }
  }
 }
}
class SmallTodayWidget:TodayWidget()
class LargeTodayWidget:TodayWidget()
