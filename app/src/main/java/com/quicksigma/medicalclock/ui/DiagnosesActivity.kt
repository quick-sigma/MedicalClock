package com.quicksigma.medicalclock.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import com.quicksigma.medicalclock.data.Db
import com.quicksigma.medicalclock.data.DbIo
import com.quicksigma.medicalclock.data.Diagnosis
import com.quicksigma.medicalclock.databinding.ActivityDiagnosesBinding
import com.quicksigma.medicalclock.databinding.ItemDiagnosisBinding

class DiagnosesActivity : AppCompatActivity() {
    private lateinit var b: ActivityDiagnosesBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityDiagnosesBinding.inflate(layoutInflater)
        setContentView(b.root)
        b.btnBack.setOnClickListener { finish() }
        b.btnNew.setOnClickListener { startActivity(Intent(this, DiagnosisEditActivity::class.java)) }
        b.etSearch.doAfterTextChanged { load(b.etSearch.text?.toString().orEmpty()) }
    }

    override fun onResume() {
        super.onResume()
        load(b.etSearch.text?.toString().orEmpty())
    }

    private fun load(query: String) {
        DbIo.run({ Db.listDiagnoses(query.takeIf { it.isNotBlank() }) }) { list ->
            if (isFinishing) return@run
            render(list)
        }
    }

    private fun render(list: List<Diagnosis>) {
        b.tvCount.text = if (list.size == 1) "1 diagnóstico" else "${list.size} diagnósticos"
        b.tvEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        b.container.removeAllViews()
        for (diag in list) {
            val item = ItemDiagnosisBinding.inflate(layoutInflater, b.container, false)
            MainActivity.bindDiagnosisItem(item, diag)
            item.root.setOnClickListener {
                startActivity(Intent(this, DiagnosisDetailActivity::class.java).putExtra("diagnosis_id", diag.id))
            }
            b.container.addView(item.root)
        }
    }
}
