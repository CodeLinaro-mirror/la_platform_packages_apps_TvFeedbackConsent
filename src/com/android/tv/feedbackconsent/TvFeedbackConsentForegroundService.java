/*
 * Copyright (C) 2025 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.tv.feedbackconsent;

import static com.android.tv.feedbackconsent.Flags.enableTfcForegroundService;
import static com.android.tv.feedbackconsent.TvFeedbackConstants.BUGREPORT_TOGGLE_ON_BY_DEFAULT;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import java.util.Objects;

/**
 * Foreground version of TvFeedbackConsentService, so that the system won't kill it. Creates a
 * notification channel with notification to keep itself alive. Uses passed in
 * TvDiagnosticInformationBinder callbacks to communicate with calling app.
 */
public final class TvFeedbackConsentForegroundService extends Service {

    private static final String TAG = TvFeedbackConsentForegroundService.class.getSimpleName();
    private static final String ACTION_START_FOREGROUND_SERVICE =
            "com.android.tv.feedbackconsent.START_FOREGROUND_SERVICE";
    private static final String ACTION_STOP_FOREGROUND_SERVICE =
            "com.android.tv.feedbackconsent.STOP_FOREGROUND_SERVICE";
    private static final int SERVICE_TIMEOUT_MS = 20 * 60 * 1000; // 20 minutes
    private static final String TV_FEEDBACK_CONSENT_NOTIFICATION_CHANNEL =
            "TvFeedbackConsentNotificationChannel";
    private static final String TV_FEEDBACK_CONSENT_NOTIFICATION_CHANNEL_NAME =
            "TvFeedbackConsentNotificationChannelName";

    final TvDiagnosticInformationBinder tvDiagnosticInformationBinder =
            new TvDiagnosticInformationBinder(this);
    private final Handler timeoutHandler = new Handler(Looper.getMainLooper());
    private final Runnable stopSelfRunnable = this::stopService;

    @Override
    public IBinder onBind(Intent intent) {
        if (!enableTfcForegroundService()) {
            return null;
        }
        tvDiagnosticInformationBinder.setBugreportSwitchOnByDefault(
                intent.getBooleanExtra(BUGREPORT_TOGGLE_ON_BY_DEFAULT, false));
        return tvDiagnosticInformationBinder;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, final int startId) {
        if (!enableTfcForegroundService() || intent == null || intent.getAction() == null) {
            return START_NOT_STICKY;
        }

        if (Objects.equals(intent.getAction(), ACTION_START_FOREGROUND_SERVICE)) {
            createDefaultChannel(this);
            // This notification doesn't actually show up on TV, but it's required to keep the
            // service alive.
            Notification notification =
                    new Notification.Builder(this)
                            .setContentTitle(getString(R.string.feedback_consent_service_title))
                            .setContentText(getString(R.string.gathering_diagnostic_information))
                            .setSmallIcon(android.R.drawable.ic_info)
                            .setChannelId(TV_FEEDBACK_CONSENT_NOTIFICATION_CHANNEL)
                            .build();
            // ID doesn't matter.
            startForeground(/* id= */ 1234, notification);
            Log.d(TAG, "Foreground service started");
            // Schedule service to stop after timeout
            timeoutHandler.postDelayed(stopSelfRunnable, SERVICE_TIMEOUT_MS);
        } else if (Objects.equals(intent.getAction(), ACTION_STOP_FOREGROUND_SERVICE)) {
            stopService();
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        timeoutHandler.removeCallbacksAndMessages(null);
        Log.d(TAG, "TvFeedbackConsentForegroundService destroyed");
    }

    private void stopService() {
        Log.d(TAG, "Stopping foreground service");
        if (timeoutHandler != null) {
            timeoutHandler.removeCallbacksAndMessages(null);
        }
        stopForeground(true);
        stopSelf();
    }

    private static void createDefaultChannel(Context context) {
        final NotificationManager nm = context.getSystemService(NotificationManager.class);
        final NotificationChannel channel =
                new NotificationChannel(
                        TV_FEEDBACK_CONSENT_NOTIFICATION_CHANNEL,
                        TV_FEEDBACK_CONSENT_NOTIFICATION_CHANNEL_NAME,
                        NotificationManager.IMPORTANCE_HIGH);
        nm.createNotificationChannel(channel);
    }
}
