package com.ikawn.wardrobe

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import com.ikawn.mirror.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import java.util.UUID

class Wardrobe : Activity() {
    // Replace null with MirrorSessionProvider { request, model ->
    //     yourBackend.createSession(request, model.apiName)
    // }. Never package a Platform key in the app.
    private val backend: MirrorSessionProvider? = null
    private val scope = MainScope()
    private val changes = MutableSharedFlow<UUID>(extraBufferCapacity = 1)
    private val looks = linkedMapOf(
        UUID.fromString("125a1eac-93ec-4e2c-9746-8e45b57e7631") to "Denim",
        UUID.fromString("9a501bf0-d031-4ee6-8750-d66b2e22acb6") to "Rose"
    )
    private var selected = looks.keys.first()
    private var job: Job? = null
    private fun jpeg(id: UUID) = assets.open(looks.getValue(id) + ".jpg").use { it.readBytes() }
    private val client by lazy { backend?.let { MirrorClient(it) { id -> jpeg(id) } } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 40, 40, 40)
            fitsSystemWindows = true
        }
        val title = TextView(this).apply { text = "Mirror Wardrobe"; textSize = 26f }
        val status = TextView(this).apply { textSize = 16f }
        val stage = FrameLayout(this)
        val reference = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        val output = FrameLayout(this)
        val choices = LinearLayout(this)
        val start = Button(this)
        fun render() {
            val state = client?.state?.value ?: MirrorState.IDLE
            val busy = job?.isCompleted == false
            val retry = state == MirrorState.CLEANUP_UNCONFIRMED
            reference.visibility = if (busy) android.view.View.GONE else android.view.View.VISIBLE
            status.text = when {
                client == null -> "Preview only · Choose a look"
                retry -> "Session closure unconfirmed"
                state == MirrorState.FAILED -> "Try-on failed. Check access and connection."
                busy -> state.name.lowercase().replaceFirstChar { it.uppercase() }
                else -> "Ready for live try-on"
            }
            start.text = when {
                client == null -> "Connect a backend to try on"
                busy -> "Stop"
                retry -> "Retry stop"
                else -> "Start live try-on"
            }
            start.isEnabled = client != null && state != MirrorState.ENDING
            for (i in 0 until choices.childCount) {
                val choice = choices.getChildAt(i)
                choice.isEnabled = choice.tag != selected && (!busy || state == MirrorState.LIVE)
            }
        }
        fun choose(id: UUID) {
            if (job?.isActive == true && !changes.tryEmit(id)) return
            selected = id
            reference.setImageBitmap(BitmapFactory.decodeStream(jpeg(id).inputStream()))
            reference.contentDescription = looks.getValue(id)
            render()
        }
        looks.forEach { (id, name) ->
            val button = Button(this).apply { text = name; tag = id; setOnClickListener { choose(id) } }
            choices.addView(button, LinearLayout.LayoutParams(0, -2, 1f))
        }
        start.setOnClickListener {
            val sdk = client ?: return@setOnClickListener
            if (job?.isCompleted == false) { job?.cancel(); return@setOnClickListener }
            val retry = sdk.state.value == MirrorState.CLEANUP_UNCONFIRMED
            if (!retry && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.CAMERA), 1)
                status.text = "Allow camera access, then tap Start again."
                return@setOnClickListener
            }
            job = scope.launch {
                try {
                    if (retry) sdk.retryEnd() else sdk.tryOn(output, selected, changes)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    Toast.makeText(this@Wardrobe, "Check camera access and session status", Toast.LENGTH_SHORT).show()
                }
            }.also { it.invokeOnCompletion { layout.post { render() } } }
            render()
        }
        layout.addView(title)
        layout.addView(status)
        stage.addView(reference, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        stage.addView(output, FrameLayout.LayoutParams(-1, -1))
        layout.addView(stage, LinearLayout.LayoutParams(-1, 0, 1f))
        layout.addView(choices)
        layout.addView(start)
        setContentView(layout)
        choose(selected)
        scope.launch { client?.state?.collect { render() } }
    }

    override fun onStop() { job?.cancel(); super.onStop() }
    override fun onDestroy() { scope.cancel(); super.onDestroy() }
}
