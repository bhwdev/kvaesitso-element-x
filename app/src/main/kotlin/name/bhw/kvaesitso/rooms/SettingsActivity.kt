package name.bhw.kvaesitso.rooms

import android.app.Activity
import android.os.Bundle
import android.text.InputType
import android.text.format.DateUtils
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.concurrent.thread

class SettingsActivity : Activity() {
    private val store by lazy { RoomStore.get(this) }
    private lateinit var content: LinearLayout
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (20 * resources.displayMetrics.density).toInt()
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(content)
        })
        show()
    }

    private fun show(message: String? = null) {
        content.removeAllViews()
        status = TextView(this)
        val session = store.session
        if (session == null) showSignIn() else showAccount(session)
        content.addView(status)
        if (message != null) status.text = message
    }

    private fun showSignIn() {
        text("Sign in with the Matrix account you use in Element X. This adds a session named " +
            "“Kvaesitso room search” to the account; it only reads the room list.")
        val user = field("Matrix ID (@name:server)", InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
        val password = field("Password", InputType.TYPE_TEXT_VARIATION_PASSWORD)
        val server = field("Homeserver address (optional)", InputType.TYPE_TEXT_VARIATION_URI)
        button("Sign in") {
            val id = user.text.toString().trim()
            val secret = password.text.toString()
            val address = server.text.toString().trim()
            run("Signing in…") {
                val homeserver = when {
                    address.isEmpty() -> MatrixApi.discover(id)
                    "://" in address -> address
                    else -> "https://$address"
                }
                store.signIn(MatrixApi(homeserver).login(id, secret))
                "Found ${store.refresh().size} rooms. Now turn the plugin on in Kvaesitso: " +
                    "Settings → Plugins, then Settings → Search → Files (or Contacts)."
            }
        }
    }

    private fun showAccount(session: Session) {
        text("Signed in as ${session.userId}")
        val updated = store.updated
        text(
            if (updated == 0L) "No room list yet"
            else "${store.rooms()?.size ?: 0} rooms, updated " +
                DateUtils.getRelativeTimeSpanString(updated, System.currentTimeMillis(), 0)
        )
        button("Refresh now") { run("Refreshing…") { "Found ${store.refresh().size} rooms." } }
        button("Sign out") {
            run("Signing out…") {
                val logout = runCatching { MatrixApi(session.homeserver, session.token).logout() }
                store.signOut()
                logout.fold(
                    { "Signed out." },
                    { "Signed out here, but the server could not be told (${it.message}). " +
                        "Remove the session “Kvaesitso room search” in Element X." },
                )
            }
        }
    }

    /** Runs [task] off the main thread, then redraws with the message it returns. */
    private fun run(progress: String, task: () -> String) {
        status.text = progress
        setEnabled(false)
        thread {
            val result = runCatching(task)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                val failed = result.exceptionOrNull()
                if (failed != null && store.session == null && content.findViewWithTag<View>("field") != null) {
                    // Keep what was typed.
                    setEnabled(true)
                    status.text = failed.message ?: failed.toString()
                } else {
                    show(result.getOrElse { it.message ?: it.toString() })
                }
            }
        }
    }

    private fun setEnabled(enabled: Boolean) {
        for (i in 0 until content.childCount) content.getChildAt(i).isEnabled = enabled
    }

    private fun text(value: String) = content.addView(TextView(this).apply { text = value })

    private fun field(label: String, variation: Int) = EditText(this).apply {
        hint = label
        tag = "field"
        inputType = InputType.TYPE_CLASS_TEXT or variation
        isSingleLine = true
    }.also(content::addView)

    private fun button(label: String, action: () -> Unit) = content.addView(Button(this).apply {
        text = label
        setOnClickListener { action() }
    })
}
