package com.mealzy.app.ui.common

import android.graphics.Color
import android.widget.FrameLayout
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.mealzy.app.R

/** Lets the sheet's own rounded background (bg_sheet) show, and opens it fully. */
fun BottomSheetDialog.openFully() = setOnShowListener {
    findViewById<FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)?.let { sheet ->
        sheet.setBackgroundColor(Color.TRANSPARENT)
        BottomSheetBehavior.from(sheet).apply {
            skipCollapsed = true
            state = BottomSheetBehavior.STATE_EXPANDED
        }
    }
}
