package com.neodhizuku.more.data.settings.repo

enum class InsufficientMode {
    /**
     * 返回失败。
     * 默认项。客户端会收到 SecurityException，通常会显式报错或降级。
          */
    RETURN_FAIL,

    /**
     * 返回成功但不执行。
     * 返回成功，操作不执行。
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
