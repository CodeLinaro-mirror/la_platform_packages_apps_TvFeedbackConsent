/*
 * Copyright (C) 2024 The Android Open Source Project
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

import android.content.Context;
import android.os.BugreportManager;
import android.os.BugreportParams;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.RemoteException;
import android.os.BugreportManager.BugreportCallback;
import android.util.Log;

import java.util.concurrent.Executor;

final class TvFeedbackBugreportHelper {

    private static final String TAG = TvFeedbackBugreportHelper.class.getSimpleName();

    static void startBugreport(boolean bugreportConsented, Context packageContext,
        ITvDiagnosticInformationManagerCallback callback, ParcelFileDescriptor bugreportFd) {
        BugreportCallbackImpl bugreportCallback = new BugreportCallbackImpl(callback);

        if (!bugreportConsented) {
            Log.d(TAG, "User denied consent to share bugreport");
            bugreportCallback.onError(
                BugreportCallback.BUGREPORT_ERROR_USER_DENIED_CONSENT);
            return;
        }

        BugreportManager bugreportManager =
            packageContext.getSystemService(BugreportManager.class);
        if (bugreportManager == null) {
            Log.d(TAG, "BugreportManager is not available");
            bugreportCallback.onError(
                BugreportCallback.BUGREPORT_ERROR_RUNTIME);
            return;
        }

        final Executor executor = runnable -> {
            new Handler(Looper.getMainLooper()).post(runnable);
        };

        bugreportManager.startBugreport(bugreportFd,
            /* screenshotFd= */ null,
            new BugreportParams(BugreportParams.BUGREPORT_MODE_FULL),
            executor,
            bugreportCallback);
        Log.d(TAG, "Bugreport started successfully");
    }

    static final class BugreportCallbackImpl extends BugreportCallback {
        private final ITvDiagnosticInformationManagerCallback mCallback;

        BugreportCallbackImpl(ITvDiagnosticInformationManagerCallback callback) {
            mCallback = callback;
        }

        @Override
        public void onError(@BugreportErrorCode int errorCode) {
            Log.d(TAG, "Error generating bugreport: " + errorCode);
            try {
                mCallback.onBugreportError(errorCode);
            } catch (RemoteException ex) {
                throw new RuntimeException(ex);
            }
        }

        @Override
        public void onFinished() {
            Log.d(TAG, "Bugreport generated successfully");
            try {
                mCallback.onBugreportFinished();
            } catch (RemoteException ex) {
                throw new RuntimeException(ex);
            }
        }
    }
}