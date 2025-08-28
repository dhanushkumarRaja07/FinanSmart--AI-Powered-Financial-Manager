package com.finansmart.app;

import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import androidx.core.app.NotificationCompat;
import androidx.core.app.RemoteInput;

public class NotificationReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        Bundle remoteInput = RemoteInput.getResultsFromIntent(intent);

        if (remoteInput != null) {
            // Extract user reply
            CharSequence replyText = remoteInput.getCharSequence(SmsCheckingService.KEY_TEXT_REPLY);
            if (replyText == null) return;

            String subpurpose = replyText.toString().strip();
            SmsCheckingService.Subpurpose = subpurpose;

            // Show quick notification feedback
            NotificationManager notificationManager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            NotificationCompat.Builder builder = new NotificationCompat.Builder(context, SmsCheckingService.SMS_CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle("Purpose received")
                    .setContentText("Saving transaction as: " + subpurpose)
                    .setAutoCancel(true);
            notificationManager.notify(1, builder.build());

            // OPTIONAL: AI Call to refine purpose
            CallGemini.call(subpurpose, new GeminiCallback() {
                @Override
                public void onResult(String result) {
                    SmsCheckingService.purpose = result;
                    saveTransaction(context, result);
                }

                @Override
                public void onError(Throwable t) {
                    // If AI fails, use the user's subpurpose directly
                    SmsCheckingService.purpose = subpurpose;
                    saveTransaction(context, subpurpose);
                }
            });
        }
    }

    private void saveTransaction(Context context, String finalPurpose) {
        DatabaseHelper db = new DatabaseHelper(context);

        boolean rowInserted = db.insertData(
                SmsCheckingService.formattedDate,
                SmsCheckingService.merchant,
                SmsCheckingService.amount,
                SmsCheckingService.Subpurpose,
                finalPurpose
        );

        if (rowInserted) {
            new Handler(Looper.getMainLooper()).post(() -> {
                Toast.makeText(context, "Transaction saved!", Toast.LENGTH_SHORT).show();
            });
        } else {
            Toast.makeText(context, "Failed to save transaction.", Toast.LENGTH_SHORT).show();
        }
    }
}

