package com.sushanth.poplauncher.widgets.builtin.services

import android.service.notification.NotificationListenerService

/**
 * Exists only so the Music player widget may see and control active media sessions
 * (Android requires an enabled notification listener for that). It ignores notifications.
 */
class MediaListenerService : NotificationListenerService()
