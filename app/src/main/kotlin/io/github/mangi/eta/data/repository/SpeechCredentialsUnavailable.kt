package io.github.mangi.eta.data.repository

/**
 * 语音凭据无法解密。
 *
 * 与 eta-flat 同名同义，但文案不走 R / AppStrings，保持零依赖：
 * 上层（SpeechProtocol）按类型收敛成 SpeechFailure(AUTHENTICATION)。
 */
internal class SpeechCredentialsUnavailable(
    message: String = "语音凭据无法解密，请重新填写并保存",
) : Exception(message)
