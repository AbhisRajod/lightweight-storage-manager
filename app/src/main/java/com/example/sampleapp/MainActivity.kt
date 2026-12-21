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
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs

class MainActivity : Activity() {

    private lateinit var photoView: ImageView
    private lateinit var emptyText: TextView
    private val imageUris = mutableListOf<Uri>()
    private var currentIndex = 0
    private var startX = 0f

    private val PERM_REQ = 100
    private val TRASH_REQ = 101

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        photoView = findViewById(R.id.photoView)
        emptyText = findViewById(R.id.emptyText)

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
                val uri = ContentUris.withAppendedId(collection, id)
                imageUris.add(uri)
            }
        }
        currentIndex = 0
        showCurrentImage()
    }

    private fun showCurrentImage() {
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
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val dx = event.rawX - startX
                    if (abs(dx) > 250) {
                        if (dx > 0) {
                            // Swipe RIGHT -> Move to Recycle Bin
                            trashCurrentImage()
                        } else {
                            // Swipe LEFT -> Keep
                            currentIndex++
                            showCurrentImage()
                        }
                    } else {
                        // Snap back
                        view.animate().translationX(0f).rotation(0f).setDuration(150).start()
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun trashCurrentImage() {
        if (currentIndex >= imageUris.size) return
        val uri = imageUris[currentIndex]

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val pendingIntent = MediaStore.createTrashRequest(contentResolver, listOf(uri), true)
            startIntentSenderForResult(pendingIntent.intentSender, TRASH_REQ, null, 0, 0, 0)
        } else {
            Toast.makeText(this, "Native Recycle Bin requires Android 11+", Toast.LENGTH_SHORT).show()
            photoView.animate().translationX(0f).rotation(0f).setDuration(150).start()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        if (requestCode == TRASH_REQ) {
            if (resultCode == RESULT_OK) {
                currentIndex++
            }
            showCurrentImage()
        }
    }
}
