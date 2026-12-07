package com.bbchin.launcher

import android.content.res.Resources
import android.util.TypedValue
import android.view.ViewGroup

val Int.dp: Int
    get() = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        this.toFloat(),
        Resources.getSystem().displayMetrics
    ).toInt()

val Float.dp: Float
    get() = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        this,
        Resources.getSystem().displayMetrics
    )

var ViewGroup.LayoutParams.marginEnd: Int
    get() = (this as? ViewGroup.MarginLayoutParams)?.marginEnd ?: 0
    set(value) {
        (this as? ViewGroup.MarginLayoutParams)?.marginEnd = value
    }
