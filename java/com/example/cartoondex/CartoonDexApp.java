package com.example.cartoondex;

import android.app.Application;
import com.google.android.material.color.DynamicColors;

public class CartoonDexApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        DynamicColors.applyToActivitiesIfAvailable(this);
    }
}