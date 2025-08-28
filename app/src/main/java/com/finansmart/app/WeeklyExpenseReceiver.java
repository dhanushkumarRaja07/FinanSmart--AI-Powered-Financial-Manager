package com.finansmart.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

public class WeeklyExpenseReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        DatabaseHelper dbHelper = new DatabaseHelper(context);

        // Fetch weekly total
        int total = dbHelper.getTotalSpentLast7Days();

        // Send notification
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, "SMS_CHANNEL_ID")
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("Weekly Expense Summary")
                .setContentText("You spent ₹" + total + " this week!")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true);

        NotificationManagerCompat manager = NotificationManagerCompat.from(context);
        manager.notify(100, builder.build());
    }
}
