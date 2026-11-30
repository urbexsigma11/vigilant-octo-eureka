package app.automat

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.*
import rikka.shizuku.Shizuku

object Sh {
    fun ready(): Boolean = try {
        Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (e: Throwable) { false }

    fun run(cmd: String): String = try {
        val m = Shizuku::class.java.getDeclaredMethod(
            "newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java)
        m.isAccessible = true
        val p = m.invoke(null, arrayOf("sh", "-c", cmd), null, null) as Process
        val out = p.inputStream.bufferedReader().readText() + p.errorStream.bufferedReader().readText()
        p.waitFor()
        out.trim()
    } catch (e: Throwable) { "Błąd: ${e.message}" }
}

class MainActivity : Activity() {

    private val checks = ArrayList<Pair<String, CheckBox>>()
    private lateinit var status: TextView

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        val cfg = getSharedPreferences("cfg", MODE_PRIVATE)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 96, 40, 40)
        }

        status = TextView(this); root.addView(status)

        root.addView(Button(this).apply {
            text = "1. Dostęp do powiadomień (autoodpowiedzi)"
            setOnClickListener { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        })
        root.addView(Button(this).apply {
            text = "2. Połącz z Shizuku (czyszczenie)"
            setOnClickListener {
                try {
                    if (!Shizuku.pingBinder()) toast("Uruchom najpierw aplikację Shizuku")
                    else Shizuku.requestPermission(1)
                } catch (e: Throwable) { toast("Shizuku niedostępne") }
            }
        })

        root.addView(Switch(this).apply {
            text = "Autoodpowiedzi włączone"
            isChecked = cfg.getBoolean("on", false)
            setOnCheckedChangeListener { _, v -> cfg.edit().putBoolean("on", v).apply() }
        })
        val reply = EditText(this).apply {
            setText(cfg.getString("text", "Oddzwonię później."))
            hint = "Treść odpowiedzi"
        }
        root.addView(reply)
        val cd = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(cfg.getInt("cd", 10).toString())
            hint = "Odstęp między odpowiedziami do jednej osoby (min)"
        }
        root.addView(cd)
        root.addView(Button(this).apply {
            text = "Zapisz ustawienia odpowiedzi"
            setOnClickListener {
                cfg.edit().putString("text", reply.text.toString())
                    .putInt("cd", cd.text.toString().toIntOrNull() ?: 10).apply()
                toast("Zapisano")
            }
        })

        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val pm = packageManager
        val apps = pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .filter { it.first != packageName }
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase() }
        for ((pkg, label) in apps) {
            val cb = CheckBox(this).apply { text = label }
            checks.add(pkg to cb); list.addView(cb)
        }
        root.addView(TextView(this).apply { text = "\nAplikacje do wyczyszczenia:" })
        root.addView(ScrollView(this).apply { addView(list) },
            LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))

        root.addView(Button(this).apply {
            text = "WYCZYŚĆ DANE ZAZNACZONYCH"
            setOnClickListener { confirmClear() }
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        val nl = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
            ?.contains(packageName) == true
        status.text = "Powiadomienia: ${if (nl) "OK" else "brak"}  |  Shizuku: ${if (Sh.ready()) "OK" else "brak"}"
    }

    private fun confirmClear() {
        val sel = checks.filter { it.second.isChecked }.map { it.first }
        if (sel.isEmpty()) return toast("Nic nie zaznaczono")
        if (!Sh.ready()) return toast("Najpierw połącz Shizuku")
        AlertDialog.Builder(this)
            .setTitle("Usunąć dane ${sel.size} aplikacji?")
            .setMessage("Operacja jest nieodwracalna (konta, czaty, ustawienia).")
            .setPositiveButton("Wyczyść") { _, _ ->
                Thread {
                    var ok = 0
                    for (pkg in sel) if (Sh.run("pm clear $pkg").contains("Success")) ok++
                    runOnUiThread { toast("Wyczyszczono $ok z ${sel.size}") }
                }.start()
            }
            .setNegativeButton("Anuluj", null).show()
    }

    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()
}
