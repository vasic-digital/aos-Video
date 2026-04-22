// SPDX-License-Identifier: Apache-2.0
// AtmosphereSubtitleForwarder.java — forwards Nova (avos / FFmpeg) subtitle
// events to the ATMOSphere Presenter VideoOutputManager so they render on
// the secondary HDMI display when Nova is routed to TV.
//
// QA Session 26.04.01 User #6 Tier C3 — nova-player fork.
//
// Nova uses its own FFmpeg-based 'avos' native player which delivers
// subtitle cues via IMediaPlayer.OnSubtitleListener. Presenter's Tier B
// AccessibilityService view-tree observer cannot see the subtitle text
// because avos can render bitmap subtitles directly on the video surface,
// and even for text subtitles Nova often has the cue text only inside
// its native handler before any TextView is updated. This Tier C3 hook
// taps the Java-side listener, gets the Subtitle object with getText(),
// and forwards it to VideoOutputManager.routeSubtitleCue via reflection.

package com.archos.mediacenter.video.player;

import android.os.IBinder;

import com.archos.medialib.Subtitle;

public final class AtmosphereSubtitleForwarder {

    private static final String PKG = "atmosphere.nova.player";
    private static String sLastText = "";
    private static IBinder sVomBinder = null;

    private AtmosphereSubtitleForwarder() { }

    public static void forward(Subtitle subtitle) {
        String text = extractText(subtitle);
        if (text == null) text = "";
        if (text.equals(sLastText)) return;
        sLastText = text;
        try {
            IBinder binder = sVomBinder;
            if (binder == null) {
                binder = getServiceBinder("video_output");
                if (binder != null) sVomBinder = binder;
            }
            if (binder == null) return;
            Class<?> stub = Class.forName("android.media.IVideoOutputManager$Stub");
            Object vom = stub.getMethod("asInterface", IBinder.class).invoke(null, binder);
            vom.getClass()
               .getMethod("routeSubtitleCue",
                          String.class, String.class,
                          long.class, long.class, String.class)
               .invoke(vom, PKG, text, 0L, 0L, "");
        } catch (Throwable ignored) {
            // Non-ATMOSphere builds or service unavailable: best-effort.
        }
    }

    private static String extractText(Subtitle subtitle) {
        if (subtitle == null) return "";
        if (subtitle.isBitmap()) {
            // Bitmap subtitles carry no text; Presenter cannot render
            // the rasterised glyph on the secondary surface from here
            // (would require copying the Bitmap via binder). Report as
            // empty so the current cue is cleared and let the primary
            // display show the bitmap.
            return "";
        }
        try {
            String t = subtitle.getText();
            return t == null ? "" : t;
        } catch (Throwable t) {
            return "";
        }
    }

    private static IBinder getServiceBinder(String name) {
        try {
            Class<?> sm = Class.forName("android.os.ServiceManager");
            return (IBinder) sm.getMethod("getService", String.class).invoke(null, name);
        } catch (Throwable t) {
            return null;
        }
    }
}
