package com.finansmart.app;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.Build;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.os.Bundle;
import android.util.Log;
import android.util.Pair;
import android.content.pm.ServiceInfo;


import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.app.RemoteInput;

import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SmsCheckingService extends NotificationListenerService {
    private static final String TAG = "BankNotificationService";

    public static final String SMS_CHANNEL_ID = "FINANSMART_SMS_CHANNEL";
    public static final String KEY_TEXT_REPLY = "key_text_reply";

    //private static final int FOREGROUND_SERVICE_TYPE_NOTIFICATION_LISTENER = 0x00002000;

    public static Float amount;
    public static String merchant;
    public static String formattedDate;
    public static String Subpurpose;
    public static String purpose;


    private static final Map<String, Pattern> bankPatterns = new HashMap<>();

    static {
        bankPatterns.put("indbnk", Pattern.compile(
                "debited\\s+Rs\\.\\s*([0-9]+(?:\\.[0-9]+)?)\\s+on\\s+\\d{2}-\\d{2}-\\d{2}\\s+to\\s+(.*?)\\.",
                Pattern.CASE_INSENSITIVE
        ));

        bankPatterns.put("canbnk", Pattern.compile(
                "amount\\s+of\\s+INR\\s*([0-9]+(?:\\.[0-9]+)?)\\s+has\\s+been\\s+DEBITED.*?account\\s+\\w+\\s+on\\s+\\d{2}/\\d{2}/\\d{4}",
                Pattern.CASE_INSENSITIVE
        ));

        bankPatterns.put("kvb", Pattern.compile(
                "debited\\s+Rs\\.\\s*([0-9]+(?:\\.[0-9]+)?)\\s+on\\s+\\d{2}-[A-Za-z]{3}-\\d{4}\\s+to\\s+(.*?)\\s+info",
                Pattern.CASE_INSENSITIVE
        ));
    }



    @Override
    public void onCreate() {
        super.onCreate();
        startForegroundServiceNotification(); // ✅ safer here
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Uri soundUri = Uri.parse("android.resource://" + getPackageName() + "/" + R.raw.payment_alert);

            AudioAttributes audioAttributes = new AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .build();

            NotificationChannel smsChannel = new NotificationChannel(
                    SMS_CHANNEL_ID,
                    "FinanSmart SMS",
                    NotificationManager.IMPORTANCE_HIGH
            );
            smsChannel.setSound(soundUri, audioAttributes);

            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(smsChannel);
            }
        }


    }


    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {

        String packageName = sbn.getPackageName();
        Bundle extras = sbn.getNotification().extras;
        String title = extras.getString("android.title", "");
        String text = extras.getCharSequence("android.text", "").toString();

       //  You can customize this list to cover more banks or payment apps
        if (!(isBankPackage(packageName)||isBankHeader(title))) return;


        Log.d(TAG, "Notification from " + packageName + ": " + text);
        Log.d(TAG, "Package: " + packageName + ", Title: " + title + ", Text: " + text);


        Pair<String, Float> parsed = parseMerchantAndAmount(text, title);

        if (parsed == null) return;

        merchant = parsed.first;
        amount = parsed.second;
        formattedDate = new SimpleDateFormat("dd MMM yyyy HH:mm:ss", Locale.ENGLISH).format(new Date());

        DatabaseHelper db = new DatabaseHelper(getApplicationContext());
        purpose = db.getMerchantPurpose(merchant);
        Subpurpose = "Uncategorized";

        showNotification(amount, merchant);
    }


    private boolean isBankPackage(String pkg) {
        Log.d(TAG, "Detected package: " + pkg);
        return pkg.toLowerCase().contains("icici") || pkg.toLowerCase().contains("axis") ||
                pkg.toLowerCase().contains("sbi") || pkg.toLowerCase().contains("hdfc") ||
                pkg.toLowerCase().contains("phonepe") || pkg.toLowerCase().contains("indbnk") ||
                pkg.toLowerCase().contains("indianbank") || pkg.toLowerCase().contains("kvb") ||
                pkg.toLowerCase().contains("google.android.apps.messaging");  // for SMS
    }
    private boolean isBankHeader(String title) {
        if (title == null) return false;
        title = title.toLowerCase();
        return title.contains("karur vysya") || title.contains("kvb") ||
                title.contains("icici") || title.contains("sbi") ||
                title.contains("hdfc") || title.contains("axis") ||
                title.contains("canbnk") || title.contains("bob") ||
                title.contains("kotak") || title.contains("union bank") ||
                title.contains("indian bank") ||
                title.contains("indbnk");
    }

    private String getBankKeyFromHeader(String title) {
        if (title == null) return null;
        title = title.toLowerCase();
        if (title.contains("indbnk") || title.contains("indian bank")) return "indbnk";
        if (title.contains("canbnk") || title.contains("canara bank")) return "canbnk";
        if (title.contains("karur vysya") || title.contains("kvb")) return "kvb";
        return null;
    }





    private Pair<String, Float> parseMerchantAndAmount(String message, String title) {
        String bankKey = getBankKeyFromHeader(title);
        if (bankKey == null) return null;

        Pattern pattern = bankPatterns.get(bankKey);
        if (pattern == null) return null;

        Matcher matcher = pattern.matcher(message);
        if (matcher.find()) {
            String amtStr = matcher.group(1).replace(",", "");
            float amount = Float.parseFloat(amtStr);
            String merchant = matcher.groupCount() > 1 ? matcher.group(2) : "Unknown";
            return new Pair<>(merchant, amount);
        }

        return null;
    }





    private void showNotification(Float amount, String merchant) {
        Intent replyIntent = new Intent(this, NotificationReceiver.class);
        PendingIntent replyPendingIntent = PendingIntent.getBroadcast(this, 0, replyIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);

        RemoteInput remoteInput = new RemoteInput.Builder(KEY_TEXT_REPLY)
                .setLabel("Enter Purpose")
                .setChoices(new String[]{"Food", "Transport", "Groceries", "Shopping"})
                .build();

        NotificationCompat.Action replyAction = new NotificationCompat.Action.Builder(
                R.drawable.ic_notification,
                "Enter Purpose",
                replyPendingIntent)
                .addRemoteInput(remoteInput)
                .build();

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, SMS_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("Transaction Alert")
                .setContentText("You spent " + formatToINR(amount) + " at " + merchant)
                .addAction(replyAction)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH);

        NotificationManagerCompat manager = NotificationManagerCompat.from(this);
        if (ActivityCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            // TODO: Consider calling
            //    ActivityCompat#requestPermissions
            // here to request the missing permissions, and then overriding
            //   public void onRequestPermissionsResult(int requestCode, String[] permissions,
            //                                          int[] grantResults)
            // to handle the case where the user grants the permission. See the documentation
            // for ActivityCompat#requestPermissions for more details.
            return;
        }
        manager.notify(2, builder.build());
    }

    public static String formatToINR(Float amount) {
        NumberFormat currencyFormat = NumberFormat.getCurrencyInstance(new Locale("en", "IN"));
        currencyFormat.setMaximumFractionDigits(0);
        return currencyFormat.format(amount).replace("₹", "₹ ");
    }
    @SuppressLint({"ForegroundServiceType", "WrongConstant"})
    private void startForegroundServiceNotification() {
        NotificationChannel channel = null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            channel = new NotificationChannel(
                    "ForegroundChannel",
                    "Foreground Notification",
                    NotificationManager.IMPORTANCE_LOW
            );
        }
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                manager.createNotificationChannel(channel);
            }
        }

        Notification notification = new NotificationCompat.Builder(this, "ForegroundChannel")
                .setContentTitle("FinanSmart Active")
                .setContentText("Listening for bank SMS and notifications...")
                .setSmallIcon(R.drawable.ic_notification)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) { // Android 14
            startForeground(999, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(999, notification);
        }

    }


}
