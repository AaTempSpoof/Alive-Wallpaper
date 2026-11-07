package org.aliveclean;

import android.content.*;
import android.content.pm.ApplicationInfo;
import android.content.res.Resources;
import android.view.*;
import android.widget.*;
import dalvik.system.DexClassLoader;
import java.io.*;
import java.lang.reflect.InvocationTargetException;
import java.security.MessageDigest;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/** The bundled original runtime works without an installed Oplus wallpaper app. */
final class OnePlusUi extends ContextWrapper {
    private final Resources resources;
    private final Resources.Theme theme;
    private final ClassLoader loader, bridge;
    OnePlusUi(Context base) throws Exception {
        super(base);
        String digest = AssetGl.text(base.getAssets(), "ui/oneplus-ui.sha256").trim();
        if (!digest.matches("[a-f0-9]{64}")) throw new IOException("Invalid OnePlus UI checksum");
        File folder = new File(base.getCodeCacheDir(), "oneplus-ui");
        if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("UI cache unavailable");
        File apk = new File(folder, digest + ".apk");
        if (!apk.isFile()) {
            File part = File.createTempFile("ui-", ".tmp", folder);
            try {
                MessageDigest hash = MessageDigest.getInstance("SHA-256");
                try (InputStream in = base.getAssets().open("ui/oneplus-ui.apk");
                     FileOutputStream out = new FileOutputStream(part)) {
                    if (!part.setReadOnly()) throw new IOException("Cannot protect OnePlus code");
                    byte[] bytes = new byte[65536];
                    for (int n; (n = in.read(bytes)) != -1; ) {
                        out.write(bytes, 0, n);
                        hash.update(bytes, 0, n);
                    }
                    out.getFD().sync();
                }
                StringBuilder actual = new StringBuilder();
                for (byte b : hash.digest()) actual.append(String.format(java.util.Locale.ROOT, "%02x", b & 255));
                if (!digest.contentEquals(actual)) throw new IOException("OnePlus UI checksum mismatch");
                if (!part.renameTo(apk)) throw new IOException("Cannot store OnePlus UI");
            } finally {
                if (part.exists()) part.delete();
            }
        }
        // The bundled UI references ColorOS wrapper classes. Chain the loaders
        // as UI APK -> this APK -> boot so the wrappers resolve here instead of
        // failing the whole carousel on non-Oplus devices.
        ClassLoader appLoader = new DexClassLoader(base.getApplicationInfo().sourceDir,
                base.getCodeCacheDir().getPath(), null, Context.class.getClassLoader());
        loader = new DexClassLoader(apk.getPath(), base.getCodeCacheDir().getPath(), null, appLoader);
        bridge = new DexClassLoader(base.getApplicationInfo().sourceDir, base.getCodeCacheDir().getPath(), null, loader);
        ApplicationInfo info = new ApplicationInfo();
        info.packageName = "com.oplus.wallpapers";
        info.uid = android.os.Process.myUid();
        info.sourceDir = info.publicSourceDir = apk.getPath();
        info.targetSdkVersion = 35;
        resources = base.getPackageManager().getResourcesForApplication(info);
        theme = resources.newTheme();
        int style = resources.getIdentifier("HomeTheme", "style", info.packageName);
        theme.applyStyle(style, true);
    }

    View carousel(IntFunction<View> cards, int count, int spacing, Runnable changed, IntConsumer settled) throws Exception {
        try {
            return (View) bridge.loadClass("org.aliveclean.oneplus.CarouselBinding")
                    .getMethod("create", Context.class, IntFunction.class, int.class, int.class, Runnable.class, IntConsumer.class)
                    .invoke(null, this, cards, count, spacing, changed, settled);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof NoClassDefFoundError || cause instanceof ClassNotFoundException || cause instanceof LinkageError) {
                String msg = cause.getMessage();
                if (msg != null && (msg.contains("oplus") || msg.contains("Oplus") || msg.contains("OPLUS") || msg.contains("SystemProperties"))) {
                    android.util.Log.w("AliveClean", "OnePlus carousel unavailable on this device, using fallback", cause);
                    return createFallbackCarousel(getBaseContext(), cards, count, spacing, changed, settled);
                }
            }
            throw e;
        }
    }

    static View createFallbackCarousel(Context context, IntFunction<View> cards, int count, int spacing, Runnable changed, IntConsumer settled) {
        HorizontalScrollView scrollView = new HorizontalScrollView(context);
        scrollView.setHorizontalScrollBarEnabled(false);
        scrollView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scrollView.setFillViewport(true);
        scrollView.setSmoothScrollingEnabled(true);
        // The original carousel draws neighbours smaller and dimmer; the
        // fallback keeps that cue so the selected card stays obvious.
        scrollView.setClipChildren(false);
        scrollView.setClipToPadding(false);

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.HORIZONTAL);
        container.setGravity(android.view.Gravity.CENTER_VERTICAL);
        int padding = spacing / 2;
        container.setPadding(padding, 0, padding, 0);
        container.setClipChildren(false);
        container.setClipToPadding(false);

        final View[] cardViews = new View[count];
        for (int i = 0; i < count; i++) {
            View card = cards.apply(i);
            ViewGroup old = (ViewGroup) card.getParent();
            if (old != null) old.removeView(card);
            FrameLayout shell = new FrameLayout(context);
            shell.setLayoutParams(new LinearLayout.LayoutParams(card.getLayoutParams().width, card.getLayoutParams().height));
            shell.addView(card);
            container.addView(shell);
            cardViews[i] = shell;
        }

        scrollView.addView(container);

        Runnable rescale = () -> applyCarouselScale(scrollView, cardViews, spacing);

        scrollView.setOnScrollChangeListener((v, scrollX, scrollY, oldScrollX, oldScrollY) -> {
            changed.run();
            rescale.run();
            int center = v.getWidth() / 2 + scrollX;
            int nearest = -1;
            int distance = Integer.MAX_VALUE;
            for (int i = 0; i < cardViews.length; i++) {
                View child = cardViews[i];
                int childCenter = (child.getLeft() + child.getRight()) / 2;
                int current = Math.abs(childCenter - center);
                if (current < distance) {
                    distance = current;
                    nearest = i;
                }
            }
            if (nearest >= 0 && distance <= spacing / 2) {
                settled.accept(nearest);
            }
        });

        // Bounce back to the nearest card once the finger leaves the screen,
        // matching the original carousel's snap.
        scrollView.setOnTouchListener(new View.OnTouchListener() {
            private float downX;
            private boolean dragging;
            @Override public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = event.getX();
                        dragging = false;
                        break;
                    case MotionEvent.ACTION_MOVE:
                        if (Math.abs(event.getX() - downX) > 8f) dragging = true;
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (dragging) v.post(() -> snapToNearest(scrollView, cardViews));
                        break;
                }
                return false;
            }
        });

        container.post(() -> {
            changed.run();
            // Start with the first card centred instead of at scrollX=0, which
            // leaves it pinned to the right of the viewport.
            centreOn(scrollView, cardViews[0], false);
            int center = scrollView.getWidth() / 2 + scrollView.getScrollX();
            int nearest = -1;
            int distance = Integer.MAX_VALUE;
            for (int i = 0; i < cardViews.length; i++) {
                View child = cardViews[i];
                int childCenter = (child.getLeft() + child.getRight()) / 2;
                int current = Math.abs(childCenter - center);
                if (current < distance) {
                    distance = current;
                    nearest = i;
                }
            }
            if (nearest >= 0 && distance <= spacing / 2) {
                settled.accept(nearest);
            }
            rescale.run();
        });

        return scrollView;
    }

    /** Smoothly centre the card closest to the viewport middle. */
    private static void snapToNearest(HorizontalScrollView scrollView, View[] cardViews) {
        int width = scrollView.getWidth();
        if (width <= 0) return;
        int center = width / 2 + scrollView.getScrollX();
        View nearest = null;
        int distance = Integer.MAX_VALUE;
        for (View card : cardViews) {
            int cardCenter = (card.getLeft() + card.getRight()) / 2;
            int current = Math.abs(cardCenter - center);
            if (current < distance) {
                distance = current;
                nearest = card;
            }
        }
        if (nearest == null) return;
        centreOn(scrollView, nearest, true);
    }

    /** Scroll so the given card sits in the middle of the viewport. */
    private static void centreOn(HorizontalScrollView scrollView, View card, boolean animate) {
        int width = scrollView.getWidth();
        if (width <= 0 || card == null) return;
        int target = (card.getLeft() + card.getRight()) / 2 - width / 2;
        target = Math.max(0, target);
        if (animate) scrollView.smoothScrollTo(target, 0);
        else scrollView.scrollTo(target, 0);
    }

    /** Scale and dim each card by its distance from the viewport centre. */
    private static void applyCarouselScale(View scrollView, View[] cardViews, int spacing) {
        int width = scrollView.getWidth();
        if (width <= 0) return;
        int center = width / 2 + scrollView.getScrollX();
        float reach = Math.max(1f, spacing * 1.5f);
        for (View card : cardViews) {
            int cardCenter = (card.getLeft() + card.getRight()) / 2;
            float distance = Math.abs(cardCenter - center) / reach;
            if (distance > 1f) distance = 1f;
            float scale = 1f - 0.18f * distance;
            card.setPivotX(card.getWidth() / 2f);
            card.setPivotY(card.getHeight() / 2f);
            card.setScaleX(scale);
            card.setScaleY(scale);
            card.setAlpha(1f - 0.45f * distance);
        }
    }

    @Override public Resources getResources() { return resources; }
    @Override public android.content.res.AssetManager getAssets() { return resources.getAssets(); }
    @Override public Resources.Theme getTheme() { return theme; }
    @Override public ClassLoader getClassLoader() { return loader; }
    @Override public Context getApplicationContext() { return this; }
    @Override public Object getSystemService(String name) {
        if (LAYOUT_INFLATER_SERVICE.equals(name)) return LayoutInflater.from(getBaseContext()).cloneInContext(this);
        return super.getSystemService(name);
    }
}
