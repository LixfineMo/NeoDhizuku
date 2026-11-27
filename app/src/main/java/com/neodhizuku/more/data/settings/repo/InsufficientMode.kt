package com.neodhizuku.more.data.settings.repo

/**
 * InsufficientMode
 * ()
 * 当前身份等级不足以执行某项操作时的回应方式
 * 与 [DenyMode] 的触发场景互斥；无论哪种回应，操作意图均记入调用日志
 */
enum class InsufficientMode {
    /**
     * 返回失败。
     * 默认项。客户端会收到 SecurityException，通常会显式报错或降级。
     * 明确告知失败可以避免"以为生效了实际没有"这类难以排查的问题。
     */
    RETURN_FAIL,

    /**
     * 返回成功但不执行。
     * 客户端以为操作生效了，实际什么都没发生。
     * 适用于对异常响应很差（直接崩溃）的客户端。
     */
    RETURN_SUCCESS,

    /** 不做任何处理：挂起，客户端无限等待。 */
    NO_ACTION;

    companion object {
        /** 默认值：返回失败 */
        val DEFAULT = RETURN_FAIL

        fun from(value: String?): InsufficientMode =
            entries.firstOrNull { it.name == value } ?: DEFAULT
    }
}
