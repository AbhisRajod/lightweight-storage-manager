package com.example.sampleapp

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ContentUris
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs

class MainActivity : Activity() {

    private lateinit var photoView: ImageView
    private lateinit var deleteLabel: TextView
    private lateinit var keepLabel: TextView
    private lateinit var trashAllBtn: Button
    private lateinit var emptyText: TextView

    private val imageUris = mutableListOf<Uri>()
    private val pendingTrashUris = mutableListOf<Uri>()
    private var currentIndex = 0
    private var startX = 0f

    private val PERM_REQ = 100
    private val TRASH_REQ = 101

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        photoView = findViewById(R.id.photoView)
        deleteLabel = findViewById(R.id.deleteLabel)
        keepLabel = findViewById(R.id.keepLabel)
        trashAllBtn = findViewById(R.id.trashAllBtn)
        emptyText = findViewById(R.id.emptyText)

        trashAllBtn.setOnClickListener {
            sendBatchToTrash()
        }

        setupSwipe()
        checkPermissionAndLoad()
    }

    private fun checkPermissionAndLoad() {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

        if (checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED) {
            loadImages()
        } else {
            requestPermissions(arrayOf(perm), PERM_REQ)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        if (requestCode == PERM_REQ && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            loadImages()
        } else {
            Toast.makeText(this, "Storage permission is required to view photos", Toast.LENGTH_SHORT).show()
        }
    }

    private fun loadImages() {
        imageUris.clear()
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(MediaStore.Images.Media._ID)
        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"

        contentResolver.query(collection, projection, null, null, sortOrder)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                imageUris.add(ContentUris.withAppendedId(collection, id))
            }
        }
        currentIndex = 0
        showCurrentImage()
    }

    private fun showCurrentImage() {
        deleteLabel.alpha = 0f
        keepLabel.alpha = 0f

        if (currentIndex >= imageUris.size) {
            photoView.visibility = View.GONE
            emptyText.visibility = View.VISIBLE
            return
        }
        photoView.visibility = View.VISIBLE
        emptyText.visibility = View.GONE
        photoView.translationX = 0f
        photoView.rotation = 0f
        photoView.setImageURI(imageUris[currentIndex])
    }

    private fun updateTrashButton() {
        if (pendingTrashUris.isEmpty()) {
            trashAllBtn.visibility = View.GONE
        } else {
            trashAllBtn.visibility = View.VISIBLE
            trashAllBtn.text = "Move ${pendingTrashUris.size} to Trash"
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupSwipe() {
        photoView.setOnTouchListener { view, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.rawX
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - startX
                    view.translationX = dx
                    view.rotation = dx / 30f

                    val alpha = (abs(dx) / 250f).coerceIn(0f, 1f)
                    if (dx > 0) {
                        deleteLabel.alpha = alpha
                        keepLabel.alpha = 0f
                    } else {
                        keepLabel.alpha = alpha
                        deleteLabel.alpha = 0f
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val dx = event.rawX - startX
                    if (abs(dx) > 250) {
                        if (dx > 0) {
                            // Swipe RIGHT -> Queue for Recycle Bin
                            pendingTrashUris.add(imageUris[currentIndex])
                            updateTrashButton()
                        }
                        currentIndex++
                        showCurrentImage()
                    } else {
                        // Snap back and hide labels
                        view.animate().translationX(0f).rotation(0f).setDuration(150).start()
                        deleteLabel.animate().alpha(0f).setDuration(150).start()
                        keepLabel.animate().alpha(0f).setDuration(150).start()
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun sendBatchToTrash() {
        if (pendingTrashUris.isEmpty()) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val pendingIntent = MediaStore.createTrashRequest(contentResolver, pendingTrashUris, true)
            startIntentSenderForResult(pendingIntent.intentSender, TRASH_REQ, null, 0, 0, 0)
        } else {
            Toast.makeText(this, "Native Recycle Bin requires Android 11+", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        if (requestCode == TRASH_REQ) {
            if (resultCode == RESULT_OK) {
                Toast.makeText(this, "Moved ${pendingTrashUris.size} photo(s) to Trash", Toast.LENGTH_SHORT).show()
                pendingTrashUris.clear()
                updateTrashButton()
            }
        }
    }
}
