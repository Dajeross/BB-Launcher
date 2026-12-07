package com.bbchin.launcher

import android.content.res.Resources
import android.util.TypedValue
import android.view.ViewGroup

fun dp(value: Int): Int =
    TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        Resources.getSystem().displayMetrics
    ).toInt()

var ViewGroup.LayoutParams.marginEnd: Int
    get() = (this as? ViewGroup.MarginLayoutParams)?.marginEnd ?: 0
    set(value) {
        (this as? ViewGroup.MarginLayoutParams)?.marginEnd = value
    }
