package dev.lucy.app

import android.content.Context
import android.view.ViewGroup
import android.webkit.WebView

fun lucyView(context: Context, happy: Boolean = false) = WebView(context).apply {
    layoutParams = ViewGroup.LayoutParams(-1, -1)
    setBackgroundColor(0)
    val style = "width:100vw;height:100vh;object-fit:contain"
    val outfit = context.getSharedPreferences("lucy", 0).getString("outfit", "#1B1A21")!!
    val art = if (context.assets.list("character")?.contains("lucy.png") == true) {
        """<img src="lucy.png" style="$style">"""
    } else {
        var svg = context.assets.open("character/lucy_rig.svg").bufferedReader().readText()
        svg = svg.replace("#1B1A21", outfit).replaceFirst("<svg ", "<svg style=\"$style\" ")
        if (happy) svg = svg.replace("id=\"normal\"", "id=\"normal\" display=\"none\"")
            .replace("id=\"feliz\" display=\"none\"", "id=\"feliz\"")
        svg
    }
    loadDataWithBaseURL("file:///android_asset/character/", "<body style=\"margin:0;overflow:hidden\">$art</body>", "text/html", "utf-8", null)
}
