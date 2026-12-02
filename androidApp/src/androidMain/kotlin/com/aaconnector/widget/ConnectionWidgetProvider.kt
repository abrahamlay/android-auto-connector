package com.aaconnector.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.aaconnector.MainActivity
import com.aaconnector.R
import com.aaconnector.connection.CarLink
import com.aaconnector.connection.ConnectionPhase
import com.aaconnector.connection.ConnectionSnapshot
import com.aaconnector.connection.ConnectionStateHolder
import com.aaconnector.connection.WIDGET_REFRESH_ACTION
import com.aaconnector.connection.WirelessPhase
import com.aaconnector.service.UsbLinkForegroundService

class ConnectionWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { updateWidget(context, manager, it) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == WIDGET_REFRESH_ACTION) updateAll(context)
    }

    companion object {
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, ConnectionWidgetProvider::class.java)
            manager.getAppWidgetIds(component).forEach { updateWidget(context, manager, it) }
        }

        private fun updateWidget(context: Context, manager: AppWidgetManager, id: Int) {
            val views = RemoteViews(context.packageName, R.layout.connection_widget)
            val snapshot = ConnectionStateHolder.snapshot
            val state = widgetState(context, snapshot)

            views.setTextViewText(R.id.widget_status, state.title)
            views.setTextViewText(R.id.widget_detail, state.detail)
            views.setViewVisibility(R.id.widget_connect, if (state.showConnect) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.widget_disconnect, if (state.showDisconnect) View.VISIBLE else View.GONE)

            val connectIntent = Intent(context, MainActivity::class.java).apply {
                action = MainActivity.ACTION_WIDGET_CONNECT
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            views.setOnClickPendingIntent(
                R.id.widget_connect,
                PendingIntent.getActivity(context, id, connectIntent, pendingFlags()),
            )

            val disconnectIntent = Intent(context, UsbLinkForegroundService::class.java).apply {
                action = UsbLinkForegroundService.ACTION_STOP
            }
            views.setOnClickPendingIntent(
                R.id.widget_disconnect,
                PendingIntent.getService(context, id, disconnectIntent, pendingFlags()),
            )
            views.setOnClickPendingIntent(
                R.id.widget_root,
                PendingIntent.getActivity(
                    context,
                    id + 10_000,
                    Intent(context, MainActivity::class.java),
                    pendingFlags(),
                ),
            )
            manager.updateAppWidget(id, views)
        }

        private fun pendingFlags(): Int = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        private fun widgetState(context: Context, snapshot: ConnectionSnapshot): WidgetState {
            val car = snapshot.target?.name ?: snapshot.carName
            return when {
                snapshot.phase == ConnectionPhase.STREAMING -> WidgetState(
                    title = context.getString(R.string.widget_connected),
                    detail = car?.let { context.getString(R.string.widget_connected_to, it) }
                        ?: context.getString(R.string.widget_connected_ready),
                    showConnect = false,
                    showDisconnect = true,
                )
                snapshot.wireless == WirelessPhase.RECONNECTING || snapshot.phase == ConnectionPhase.RECONNECTING -> WidgetState(
                    title = context.getString(R.string.widget_reconnecting),
                    detail = car?.let { context.getString(R.string.widget_reconnecting_to, it) }
                        ?: context.getString(R.string.widget_reconnecting_generic),
                    showConnect = false,
                    showDisconnect = true,
                )
                snapshot.phase == ConnectionPhase.ATTACHED || snapshot.phase == ConnectionPhase.SNIFFING ||
                    snapshot.wireless == WirelessPhase.SEARCHING || snapshot.wireless == WirelessPhase.CONNECTING -> WidgetState(
                    title = context.getString(R.string.widget_connecting),
                    detail = context.getString(R.string.widget_connecting_detail),
                    showConnect = false,
                    showDisconnect = true,
                )
                snapshot.phase == ConnectionPhase.ERROR || snapshot.wireless == WirelessPhase.FAILED ||
                    snapshot.wireless == WirelessPhase.NOT_FOUND || snapshot.wireless == WirelessPhase.WIFI_OFF -> WidgetState(
                    title = context.getString(R.string.widget_ready),
                    detail = snapshot.lastError ?: context.getString(R.string.widget_retry_detail),
                    showConnect = true,
                    showDisconnect = false,
                )
                else -> WidgetState(
                    title = context.getString(R.string.widget_ready),
                    detail = if (snapshot.link == CarLink.WIRELESS) context.getString(R.string.widget_wireless_ready)
                    else context.getString(R.string.widget_ready_detail),
                    showConnect = true,
                    showDisconnect = false,
                )
            }
        }

    }

    private data class WidgetState(
        val title: String,
        val detail: String,
        val showConnect: Boolean,
        val showDisconnect: Boolean,
    )
}
