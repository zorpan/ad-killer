package com.zorpan.adkiller.service.capture

import android.graphics.Rect
import android.os.Build
import android.os.Parcel
import android.os.Parcelable

/**
 * 节点 DTO（不持有 AccessibilityNodeInfo，避免泄漏 / 跨进程问题）。
 * 同进程通过 [NodeCaptureBridge] 的 StateFlow 传递，也支持 Parcelable 以便通过 Intent extra 传递给 RuleEditor。
 */
data class CapturedNode(
    val packageName: String,
    val className: String,
    val text: String?,
    val description: String?,
    val viewId: String?,
    val clickable: Boolean,
    val visible: Boolean,
    val bounds: Rect,
    val depth: Int,
    val indexPath: String
) : Parcelable {

    /** UI 展示用的"显著标识"。 */
    fun displayLabel(): String {
        if (!text.isNullOrBlank()) return text.trim()
        if (!description.isNullOrBlank()) return description.trim()
        val short = shortViewId()
        if (!short.isNullOrBlank()) return short
        return className.substringAfterLast('.')
    }

    fun shortViewId(): String? = viewId?.substringAfterLast('/')

    constructor(parcel: Parcel) : this(
        packageName = parcel.readString().orEmpty(),
        className = parcel.readString().orEmpty(),
        text = parcel.readString(),
        description = parcel.readString(),
        viewId = parcel.readString(),
        clickable = parcel.readByte() != 0.toByte(),
        visible = parcel.readByte() != 0.toByte(),
        bounds = parcel.readParcelable(Rect::class.java.classLoader) ?: Rect(),
        depth = parcel.readInt(),
        indexPath = parcel.readString().orEmpty()
    )

    override fun writeToParcel(parcel: Parcel, flags: Int) {
        parcel.writeString(packageName)
        parcel.writeString(className)
        parcel.writeString(text)
        parcel.writeString(description)
        parcel.writeString(viewId)
        parcel.writeByte(if (clickable) 1 else 0)
        parcel.writeByte(if (visible) 1 else 0)
        parcel.writeParcelable(bounds, flags)
        parcel.writeInt(depth)
        parcel.writeString(indexPath)
    }

    override fun describeContents(): Int = 0

    companion object CREATOR : Parcelable.Creator<CapturedNode> {
        override fun createFromParcel(parcel: Parcel): CapturedNode = CapturedNode(parcel)
        override fun newArray(size: Int): Array<CapturedNode?> = arrayOfNulls(size)
    }
}
