package com.example.bantayapp.activities

import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.viewpager2.widget.ViewPager2
import com.bumptech.glide.Glide
import com.example.bantayapp.R
import androidx.recyclerview.widget.RecyclerView
import android.view.LayoutInflater
import android.view.ViewGroup

class FullScreenImageActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_fullscreen_image)

        val imageUrl = intent.getStringExtra("imageUrl") ?: ""
        val imageUrls = intent.getStringArrayListExtra("imageUrls")
        val startIndex = intent.getIntExtra("startIndex", 0)

        val btnClose = findViewById<ImageView>(R.id.btnCloseFullScreen)
        val viewPager = findViewById<ViewPager2>(R.id.viewPagerFullScreen)
        val tvPageIndicator = findViewById<TextView>(R.id.tvPageIndicator)

        // Support both single image (old) and multiple images (new)
        val urls = when {
            imageUrls != null && imageUrls.isNotEmpty() -> imageUrls
            imageUrl.isNotEmpty() -> arrayListOf(imageUrl)
            else -> arrayListOf()
        }

        if (urls.isEmpty()) { finish(); return }

        val adapter = FullScreenImageAdapter(urls) { finish() }
        viewPager.adapter = adapter
        viewPager.setCurrentItem(startIndex, false)

        // Show indicator only for multiple images
        if (urls.size > 1) {
            tvPageIndicator.visibility = View.VISIBLE
            tvPageIndicator.text = "${startIndex + 1}/${urls.size}"
            viewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
                override fun onPageSelected(position: Int) {
                    tvPageIndicator.text = "${position + 1}/${urls.size}"
                }
            })
        } else {
            tvPageIndicator.visibility = View.GONE
        }

        btnClose.setOnClickListener { finish() }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUI()
    }

    private fun hideSystemUI() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        or View.SYSTEM_UI_FLAG_FULLSCREEN
                )
    }

    inner class FullScreenImageAdapter(
        private val urls: List<String>,
        private val onTap: () -> Unit
    ) : RecyclerView.Adapter<FullScreenImageAdapter.ImageViewHolder>() {

        inner class ImageViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val imgView: ImageView = view.findViewById(R.id.imgFullScreen)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ImageViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_fullscreen_image, parent, false)
            return ImageViewHolder(view)
        }

        override fun onBindViewHolder(holder: ImageViewHolder, position: Int) {
            Glide.with(holder.imgView.context)
                .load(urls[position])
                .into(holder.imgView)
            holder.imgView.setOnClickListener { onTap() }
        }

        override fun getItemCount() = urls.size
    }
}