package com.geosnap.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        val app = (application as GeoSnapApplication).container
        setContent { GeoSnapApp(app) }
    }

    override fun onResume() {
        super.onResume()
        // Permission may have changed in system settings while we were away.
        (application as GeoSnapApplication).container.location.refreshPermission()
    }
}
