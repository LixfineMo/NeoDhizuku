package com.neodhizuku.more.data.settings.repo

/**
 * 服务拒绝模式。
 * 决定当第三方应用来调用本服务时，服务以什么方式回应。
 * 五种模式覆盖从"正常拒绝"到"完全隐身"再到"静默挂起"的区间。
 */
enum class DenyMode {
    /**
     * 拒绝危险服务，返回失败。
     * 第三方仍可查询到服务（能确认"已授权"），但危险操作一律拒绝。
     * 这是默认模式，也是首页关闭服务后的状态。
     */
    DENY_DANGEROUS_FAIL,

    /**
     * 拒绝危险服务，返回成功。
     * 第三方以为操作生效了，实际什么都没发生。
     */
    DENY_DANGEROUS_SUCCESS,

    /**
     * 静默拒绝，返回失败。
     * 包括 `isPermissionGranted()` 之类的只读查询，危险 / 只读一律拒绝。
     * 全程不弹任何界面（连授权弹窗也不拉起），第三方只能看到调用失败，
     * 无从判断是"被拒"还是"服务本身出错"。
     */
    DENY_ALL_FAIL,

    /**
     * 静默拒绝，返回成功。
     * 第三方能拿到 binder，`isPermissionGranted()` 也返回 true，
     * 第三方能拿到 binder，`isPermissionGranted()` 返回 true，但所有操作都不执行，只回成功结果。
     * 同样不区分"危险 / 只读"，只读查询也返回空结果而非真实值。
     * 不拉起授权弹窗：`requestPermission` 直接回调"已授权"。
     */
    DENY_ALL_SUCCESS,

    /**
     * 不做任何处理。
     */
    NO_ACTION;

    companion object {
        /** 默认值：拒绝危险服务并返回失败 */
        val DEFAULT = DENY_DANGEROUS_FAIL

        fun from(value: String?): DenyMode =
            entries.firstOrNull { it.name == value } ?: DEFAULT
    }
}
