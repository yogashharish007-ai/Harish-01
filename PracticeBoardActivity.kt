package com.memorypuzzle.autosolver.ui

import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.GridLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.memorypuzzle.autosolver.R
import com.memorypuzzle.autosolver.databinding.ActivityPracticeBoardBinding

/**
 * Self-contained offline memory matching game for safely testing
 * ScreenCaptureService + ImageHasher + AutoTapAccessibilityService.
 */
class PracticeBoardActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPracticeBoardBinding
    private val handler = Handler(Looper.getMainLooper())

    private val symbols = listOf(
        "◆" to "#F59E0B",
        "▲" to "#10B981",
        "●" to "#38BDF8",
        "■" to "#F43F5E",
        "★" to "#EAB308",
        "✚" to "#2DD4BF",
        "⬟" to "#818CF8",
        "❖" to "#FB923C"
    )

    private data class CardTile(
        val symbol: String,
        val colorHex: String,
        val view: TextView,
        var revealed: Boolean = false,
        var matched: Boolean = false
    )

    private val tiles = mutableListOf<CardTile>()
    private var firstPick: Int? = null
    private var inputLocked = false
    private var pairsMatched = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPracticeBoardBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnPracticeReset.setOnClickListener { buildBoard() }
        buildBoard()
    }

    private fun buildBoard() {
        handler.removeCallbacksAndMessages(null)
        binding.gridPracticeCards.removeAllViews()
        tiles.clear()
        firstPick = null
        inputLocked = false
        pairsMatched = 0
        binding.tvPracticeStatus.text = "Pairs: 0 / ${symbols.size}"

        val deck = (symbols + symbols).shuffled()
        deck.forEachIndexed { index, (symbol, colorHex) ->
            val tv = TextView(this).apply {
                text = ""
                textSize = 34f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setBackgroundResource(R.drawable.bg_card_surface)
                setOnClickListener { onCardTap(index) }
            }

            val params = GridLayout.LayoutParams().apply {
                width = 0
                height = 0
                columnSpec = GridLayout.spec(index % 4, 1f)
                rowSpec = GridLayout.spec(index / 4, 1f)
                setMargins(12, 12, 12, 12)
            }
            binding.gridPracticeCards.addView(tv, params)
            tiles.add(CardTile(symbol, colorHex, tv))
        }
    }

    private fun onCardTap(index: Int) {
        if (inputLocked) return
        val tile = tiles[index]
        if (tile.revealed || tile.matched) return

        reveal(tile)
        val previousIndex = firstPick
        if (previousIndex == null) {
            firstPick = index
            return
        }

        val previous = tiles[previousIndex]
        if (previous.symbol == tile.symbol) {
            previous.matched = true
            tile.matched = true
            previous.view.alpha = 0.6f
            tile.view.alpha = 0.6f
            pairsMatched++
            firstPick = null
            binding.tvPracticeStatus.text = "Pairs: $pairsMatched / ${symbols.size}"
        } else {
            inputLocked = true
            handler.postDelayed({
                hide(previous)
                hide(tile)
                firstPick = null
                inputLocked = false
            }, 520L)
        }
    }

    private fun reveal(tile: CardTile) {
        tile.revealed = true
        tile.view.text = tile.symbol
        tile.view.setTextColor(Color.parseColor(tile.colorHex))
        tile.view.setBackgroundColor(ContextCompat.getColor(this, R.color.bg_elevated))
    }

    private fun hide(tile: CardTile) {
        tile.revealed = false
        tile.view.text = ""
        tile.view.setBackgroundResource(R.drawable.bg_card_surface)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
