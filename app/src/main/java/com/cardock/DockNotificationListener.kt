package com.cardock

import android.service.notification.NotificationListenerService

/**
 * Intentionally empty. Its only job is to be a component the user can grant
 * notification access to, which is what MediaSessionManager.getActiveSessions
 * checks before handing over active media controllers.
 */
class DockNotificationListener : NotificationListenerService()
