package com.finansmart.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.icu.text.SimpleDateFormat;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import java.util.Calendar;
import java.util.Map;

public class MonthlyExpenseReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        DatabaseHelper dbHelper = new DatabaseHelper(context);

        Calendar cal = Calendar.getInstance();
        SimpleDateFormat formatter = new SimpleDateFormat("yyyy-MM");

// This month
        String thisMonth = formatter.format(cal.getTime());

// Last month
        cal.add(Calendar.MONTH, -1);
        String lastMonth = formatter.format(cal.getTime());

        Map<String, Integer> current = dbHelper.getMonthlyCategoryTotals(thisMonth);
        Map<String, Integer> previous = dbHelper.getMonthlyCategoryTotals(lastMonth);

        for (String category : current.keySet()) {
            int currentAmt = current.get(category);
            int prevAmt = previous.getOrDefault(category, 0);

            if (prevAmt > 0 && currentAmt > prevAmt * 1.2) {
                String msg = "Spent ₹" + currentAmt + " on " + category + " (↑ from ₹" + prevAmt + ")";
                NotificationCompat.Builder builder = new NotificationCompat.Builder(context, "SMS_CHANNEL_ID")
                        .setSmallIcon(R.drawable.ic_notification)
                        .setContentTitle("Monthly Expense Alert")
                        .setContentText(msg)
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setAutoCancel(true);

                NotificationManagerCompat.from(context).notify((int) System.currentTimeMillis(), builder.build());
            }
        }
    }
}
