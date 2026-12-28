package com.kyronix.swadhyaa.presentation.library

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.chethan616.clearpdf.MainActivity as ArtefactMainActivity

/**
 * Trampoline redirecting directly into the embedded real Artefact application
 * (`:artefact`, backed by `libartefact.so`).
 */
class LibraryActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(Intent(this, ArtefactMainActivity::class.java))
        finish()
    }
}
