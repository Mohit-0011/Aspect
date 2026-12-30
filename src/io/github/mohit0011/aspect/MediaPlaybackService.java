/*
 * TODO Checklist — MediaPlaybackService (T1-A Foreground Background Audio + Notification):
 * [x] Low-importance notification channel (aspect_playback)
 * [x] Framework MediaSession + Notification.MediaStyle (zero AndroidX deps)
 * [x] Prev / Play-Pause / Next notification actions routed safely to MainActivity
 * [x] API 26-34 foreground service compliance (mediaPlayback type + stopSelf cleanup)
 */
package io.github.mohit0011.aspect;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.IBinder;

public final class MediaPlaybackService extends Service {
    public interface ActionBridge {
        void onServicePlayPause();
        void onServicePrev();
        void onServiceNext();
    }

    public static final String ACTION_SHOW = "io.github.mohit0011.aspect.SHOW";
    public static final String ACTION_STOP = "io.github.mohit0011.aspect.STOP";
    public static final String ACTION_TOGGLE = "io.github.mohit0011.aspect.TOGGLE";
    public static final String ACTION_PREV = "io.github.mohit0011.aspect.PREV";
    public static final String ACTION_NEXT = "io.github.mohit0011.aspect.NEXT";
    public static final String EXTRA_TITLE = "title";
    public static final String EXTRA_SUB = "sub";
    public static final String EXTRA_PLAYING = "playing";

    private static final String CHANNEL_ID = "aspect_playback";
    private static final int NOTIF_ID = 4201;
    private static volatile ActionBridge bridge;

    private MediaSession session;
    private String lastTitle = "Aspect";
    private String lastSub = "Playing audio";
    private boolean lastPlaying = true;

    public static void setBridge(ActionBridge b) { bridge = b; }

    public static void startOrUpdate(Context ctx, String title, String subtitle, boolean playing) {
        Intent i = new Intent(ctx, MediaPlaybackService.class);
        i.setAction(ACTION_SHOW);
        i.putExtra(EXTRA_TITLE, title == null ? "Aspect" : title);
        i.putExtra(EXTRA_SUB, subtitle == null ? "" : subtitle);
        i.putExtra(EXTRA_PLAYING, playing);
        try {
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i);
            else ctx.startService(i);
        } catch (Throwable ignored) {}
    }

    public static void stopService(Context ctx) {
        try {
            ctx.stopService(new Intent(ctx, MediaPlaybackService.class));
        } catch (Throwable ignored) {}
    }

    @Override
    public void onCreate() {
        super.onCreate();
        ensureChannel();
        session = new MediaSession(this, "AspectMedia");
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { if (bridge != null) bridge.onServicePlayPause(); }
            @Override public void onPause() { if (bridge != null) bridge.onServicePlayPause(); }
            @Override public void onSkipToNext() { if (bridge != null) bridge.onServiceNext(); }
            @Override public void onSkipToPrevious() { if (bridge != null) bridge.onServicePrev(); }
        });
        session.setActive(true);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : ACTION_SHOW;
        if (ACTION_STOP.equals(action)) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_TOGGLE.equals(action) && bridge != null) {
            bridge.onServicePlayPause();
            lastPlaying = !lastPlaying;
        } else if (ACTION_PREV.equals(action) && bridge != null) {
            bridge.onServicePrev();
        } else if (ACTION_NEXT.equals(action) && bridge != null) {
            bridge.onServiceNext();
        } else if (intent != null && ACTION_SHOW.equals(action)) {
            String t = intent.getStringExtra(EXTRA_TITLE);
            String s = intent.getStringExtra(EXTRA_SUB);
            if (t != null) lastTitle = t;
            if (s != null) lastSub = s;
            lastPlaying = intent.getBooleanExtra(EXTRA_PLAYING, true);
        }
        updateSession();
        Notification n = buildNotification();
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            } else {
                startForeground(NOTIF_ID, n);
            }
        } catch (Throwable ignored) {
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private void updateSession() {
        if (session == null) return;
        session.setMetadata(new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, lastTitle)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, lastSub)
                .build());
        long actions = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE
                | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SKIP_TO_NEXT
                | PlaybackState.ACTION_SKIP_TO_PREVIOUS;
        session.setPlaybackState(new PlaybackState.Builder()
                .setActions(actions)
                .setState(lastPlaying ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED,
                        PlaybackState.PLAYBACK_POSITION_UNKNOWN, lastPlaying ? 1f : 0f)
                .build());
    }

    private Notification buildNotification() {
        int piFlags = PendingIntent.FLAG_UPDATE_CURRENT
                | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        PendingIntent openApp = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), piFlags);
        PendingIntent prevPi = PendingIntent.getService(this, 1,
                new Intent(this, MediaPlaybackService.class).setAction(ACTION_PREV), piFlags);
        PendingIntent togglePi = PendingIntent.getService(this, 2,
                new Intent(this, MediaPlaybackService.class).setAction(ACTION_TOGGLE), piFlags);
        PendingIntent nextPi = PendingIntent.getService(this, 3,
                new Intent(this, MediaPlaybackService.class).setAction(ACTION_NEXT), piFlags);

        Notification.MediaStyle style = new Notification.MediaStyle()
                .setShowActionsInCompactView(0, 1, 2);
        if (session != null) style.setMediaSession(session.getSessionToken());

        return new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(lastTitle)
                .setContentText(lastSub.isEmpty() ? "Aspect background audio" : lastSub)
                .setContentIntent(openApp)
                .setOngoing(lastPlaying)
                .addAction(new Notification.Action.Builder(null, "Prev", prevPi).build())
                .addAction(new Notification.Action.Builder(null, lastPlaying ? "Pause" : "Play", togglePi).build())
                .addAction(new Notification.Action.Builder(null, "Next", nextPi).build())
                .setStyle(style)
                .build();
    }

    private void ensureChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null && nm.getNotificationChannel(CHANNEL_ID) == null) {
                NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "Background Playback",
                        NotificationManager.IMPORTANCE_LOW);
                ch.setDescription("Controls for background video audio");
                nm.createNotificationChannel(ch);
            }
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (session != null) {
            try { session.setActive(false); session.release(); } catch (Throwable ignored) {}
            session = null;
        }
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
