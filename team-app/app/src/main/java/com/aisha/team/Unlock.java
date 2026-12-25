package com.aisha.team;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.CancellationSignal;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** ASHISH TEAM v6.5 (25 Dec 2026): Revenue opens with the lock of the admin's own phone (fingerprint, face, PIN or pattern). The Revenue
 *  password is typed once on that phone and then kept locked with a key that never leaves the phone; logging out forgets it. */
final class Unlock {
    static final int REQ = 71;
    static SecretKey testKey; // tests only: there is no key store on a computer
    interface Result { void done(boolean ok); }
    private static SharedPreferences prefs(Context c) { return c.getApplicationContext().getSharedPreferences("aisha_unlock", Context.MODE_PRIVATE); }

    /** The phone itself has a lock. */
    static boolean phone(Context c) { KeyguardManager k = (KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE); return BuildConfig.IS_AAROHI && k != null && k.isDeviceSecure(); }
    static boolean on(Context c) { return phone(c) && !prefs(c).getString("v", "").isEmpty(); }
    /** The admin switched it off: a typed password is not kept again until he switches it on. */
    static boolean off(Context c) { return prefs(c).getBoolean("off", false); }
    static void off(Context c, boolean v) { prefs(c).edit().putBoolean("off", v).apply(); if (v) forget(c); }
    static void forget(Context c) { prefs(c).edit().remove("v").apply(); }

    private static SecretKey key() throws Exception {
        if (testKey != null) return testKey;
        KeyStore s = KeyStore.getInstance("AndroidKeyStore"); s.load(null);
        SecretKey k = (SecretKey) s.getKey("revenue", null);
        if (k != null) return k;
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder("revenue", KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return g.generateKey();
    }
    static boolean keep(Context c, String pin) {
        if (!phone(c) || off(c)) return false;
        try {
            Cipher x = Cipher.getInstance("AES/GCM/NoPadding"); x.init(Cipher.ENCRYPT_MODE, key());
            prefs(c).edit().putString("v", Base64.encodeToString(x.getIV(), Base64.NO_WRAP) + "." + Base64.encodeToString(x.doFinal(pin.getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP)).apply();
            return true;
        } catch (Exception e) { forget(c); return false; }
    }
    /** Only after ask() said yes. "" = could not be read, the password has to be typed. */
    static String read(Context c) {
        try {
            String[] p = prefs(c).getString("v", "").split("\\.");
            Cipher x = Cipher.getInstance("AES/GCM/NoPadding"); x.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Base64.decode(p[0], Base64.NO_WRAP)));
            return new String(x.doFinal(Base64.decode(p[1], Base64.NO_WRAP)), StandardCharsets.UTF_8);
        } catch (Exception e) { forget(c); return ""; }
    }

    /** Shows the phone's own lock. Before Android 11 the answer comes to onActivityResult with REQ (Android asks fingerprint or PIN there). */
    static CancellationSignal ask(Activity a, Result r) {
        if (Build.VERSION.SDK_INT >= 30) {
            CancellationSignal stop = new CancellationSignal();
            new BiometricPrompt.Builder(a).setTitle("Open Revenue").setSubtitle("Use your fingerprint, face or phone lock").setConfirmationRequired(false)
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK | BiometricManager.Authenticators.DEVICE_CREDENTIAL).build()
                .authenticate(stop, a.getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
                    @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult x) { r.done(true); }
                    @Override public void onAuthenticationError(int code, CharSequence m) { r.done(false); }
                });
            return stop;
        }
        KeyguardManager k = (KeyguardManager) a.getSystemService(Context.KEYGUARD_SERVICE);
        Intent i = k.createConfirmDeviceCredentialIntent("Open Revenue", "Use your fingerprint or phone lock");
        if (i == null) r.done(false); else a.startActivityForResult(i, REQ);
        return null;
    }
}
