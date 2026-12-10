package org.odclcslkrpb5k.crossing

import android.app.Activity
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.ImageButton
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import org.odclcslkrpb5k.crossing.adapters.ProgressStore
import org.odclcslkrpb5k.crossing.core.Heroes
import org.odclcslkrpb5k.crossing.core.Land
import org.odclcslkrpb5k.crossing.core.Level
import org.odclcslkrpb5k.crossing.core.Outcome
import org.odclcslkrpb5k.crossing.core.Progress
import org.odclcslkrpb5k.crossing.core.World

/**
 * The game, full screen: the map first, then a land's crossings, one after another. Reaching the
 * far side moves her to the land's next crossing; the last one frees the land's creature and goes
 * back to the map, where the next land has opened. Back (or the map button) leaves a crossing for
 * the map; a crossing left half done is played again from its start. Her progress is read on the
 * disk thread before the map shows, and saved there whenever a crossing is finished.
 */
class MainActivity : Activity() {
    private val game by lazy { GameView(this) }
    private val map by lazy { MapView(this) }
    private val store by lazy { ProgressStore(filesDir) }
    private var loaded = false
    private var progress = Progress()

    /** The character she chose (its place in Heroes.ALL), saved with her progress. */
    private var hero = 0
    private val picker by lazy {
        HeroPicker(
            this,
            opened = { pickerOpened() },
            chose = { choose(it) },
            dismiss = { closePicker() },
        )
    }
    private val toMap by lazy {
        ImageButton(this).apply {
            setImageResource(R.drawable.ic_map)
            contentDescription = "map"
            background =
                GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(BUTTON)
                    setStroke(dp(RING), BUTTON_EDGE)
                }
            setOnClickListener { showMap() }
        }
    }
    private val backFromPicker = OnBackInvokedCallback { closePicker() }
    private val backToMap = OnBackInvokedCallback { showMap() }
    private var playing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val size = dp(HeroPicker.BUTTON_DP)
        val corner = {
            FrameLayout.LayoutParams(size, size, Gravity.TOP or Gravity.END).apply {
                setMargins(dp(MARGIN), dp(MARGIN), dp(MARGIN), dp(MARGIN))
            }
        }
        setContentView(
            FrameLayout(this).apply {
                addView(game)
                addView(map)
                addView(toMap, corner())
                addView(picker.button, corner())
                addView(picker.scrim, FrameLayout.LayoutParams(MATCH, MATCH))
                addView(picker.panel, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))
            }
        )
        game.visibility = View.GONE
        toMap.visibility = View.GONE
        // Nothing to choose or play until her progress is read.
        picker.button.isEnabled = false
        map.onPlay = { play(it) }
        game.onFinished = { finished(it) }
        disk.execute {
            val read = store.load()
            val all = Land.entries.associateWith { Progress.starsThereAre(it, GameView.SEED) }
            main.post {
                if (!isDestroyed) {
                    progress = read
                    hero = Heroes.playable(read.hero, read.finished)
                    map.starsThereAre = all
                    showMap()
                    picker.button.isEnabled = true
                    loaded = true
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (canPlay()) game.resume()
    }

    override fun onPause() {
        super.onPause()
        game.pause()
    }

    override fun onDestroy() {
        super.onDestroy()
        game.release()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) return
        window.insetsController?.let {
            it.hide(WindowInsets.Type.systemBars())
            it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        if (canPlay()) game.resume()
    }

    private fun canPlay() = loaded && playing && !picker.isOpen

    /** The map, with the picker's button; a crossing under way is dropped. */
    private fun showMap() {
        if (playing) onBackInvokedDispatcher.unregisterOnBackInvokedCallback(backToMap)
        playing = false
        game.pause()
        game.visibility = View.GONE
        toMap.visibility = View.GONE
        map.progress = progress
        map.hero = Heroes.ALL[hero]
        map.visibility = View.VISIBLE
        picker.button.visibility = View.VISIBLE
        picker.show(hero, progress.finished)
    }

    /** Plays [land] from its next crossing. */
    private fun play(land: Land) {
        if (!loaded || playing) return
        playing = true
        onBackInvokedDispatcher.registerOnBackInvokedCallback(
            OnBackInvokedDispatcher.PRIORITY_DEFAULT,
            backToMap,
        )
        map.visibility = View.GONE
        picker.button.visibility = View.GONE
        game.visibility = View.VISIBLE
        toMap.visibility = View.VISIBLE
        start(land, progress.nextCrossing(land))
        if (hasWindowFocus()) game.resume()
    }

    private fun start(land: Land, crossing: Int) {
        val chosen = Heroes.ALL[hero]
        game.hero = chosen
        game.progress = progress
        // The last crossing of a land not yet finished frees its creature.
        val frees = crossing == Land.CROSSINGS && !progress.of(land).finished
        game.freed = Heroes.freedBy(land)?.takeIf { frees }?.let { Heroes.ALL[it].sprite }
        val level = Level.make(land, crossing, GameView.SEED)
        // Stars she already has are gone from the crossing: what is left is what she is missing.
        game.start(World(level, chosen.power, kept = progress.keptRows(level)))
    }

    /** A crossing finished: saved, then the next crossing, or the map after the land's last. */
    private fun finished(world: World) {
        val level = world.level
        val before = progress.finished
        progress = progress.crossed(level, world.taken).copy(hero = hero)
        save(progress)
        if (level.crossing < Land.CROSSINGS) {
            start(level.land, level.crossing + 1)
        } else {
            showMap()
            if (progress.finished != before)
                picker.show(hero, progress.finished, unlockedNow = true)
        }
    }

    /** She chose [chosen]: it plays from now, and is saved. */
    private fun choose(chosen: Int) {
        hero = chosen
        map.hero = Heroes.ALL[chosen]
        progress = progress.copy(hero = chosen)
        closePicker()
        save(progress)
    }

    /** Back closes the picker while it is open. */
    private fun pickerOpened() {
        onBackInvokedDispatcher.registerOnBackInvokedCallback(
            OnBackInvokedDispatcher.PRIORITY_OVERLAY,
            backFromPicker,
        )
    }

    private fun closePicker() {
        onBackInvokedDispatcher.unregisterOnBackInvokedCallback(backFromPicker)
        picker.close()
        picker.show(hero, progress.finished)
    }

    private fun save(p: Progress) {
        disk.execute {
            val saved = store.save(p)
            if (saved is Outcome.Err) Log.w(TAG, "progress not saved: ${saved.error}")
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private companion object {
        const val TAG = "MainActivity"
        const val MARGIN = 12
        const val RING = 4
        const val BUTTON = 0xFFFFFFFF.toInt()
        const val BUTTON_EDGE = 0xFFD9CCF5.toInt()
        const val WRAP = FrameLayout.LayoutParams.WRAP_CONTENT
        const val MATCH = FrameLayout.LayoutParams.MATCH_PARENT
        /** The one thread that reads and writes progress, in the order asked. */
        val disk: ExecutorService = Executors.newSingleThreadExecutor()
        val main = Handler(Looper.getMainLooper())
    }
}
