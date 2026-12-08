package io.github.mangi.eta.ui.state

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 系统照片选择器 URI 判定。
 *
 * 这条判定决定「读图失败」要不要转成「改用文档选择器」，
 * 判错的两个方向都有代价：
 *  - 漏判（应回退没回退）：用户继续对着「读取图片失败」猜自己选错了图；
 *  - 误判（不该回退却回退）：真正的问题（文件损坏、权限异常）被掩盖成「换个选择器试试」。
 */
class PhotoPickerFallbackTest {

    @Test
    fun detectsPhotoPickerMediaUris() {
        assertTrue(
            PhotoPickerFallback.isSystemPickerUri(
                "content://media/picker/0/com.android.providers.media.photopicker/media/1000000033",
            ),
        )
        assertTrue(
            PhotoPickerFallback.isSystemPickerUri(
                "content://media/picker_get_content/0/com.android.providers.media.photopicker/media/1000",
            ),
        )
        // 厂商相册也走 photo picker，authority 带 .media 后缀。
        assertTrue(
            PhotoPickerFallback.isSystemPickerUri(
                "content://com.google.android.apps.photos.media/picker/0/media/9",
            ),
        )
    }

    @Test
    fun ignoresDocumentAndMediaStoreUris() {
        // 文档选择器：用户自己选的，读不到就该按普通错误处理。
        assertFalse(
            PhotoPickerFallback.isSystemPickerUri(
                "content://com.android.providers.media.documents/document/image%3A123",
            ),
        )
        // 普通媒体库 URI：不是 picker 产物。
        assertFalse(
            PhotoPickerFallback.isSystemPickerUri("content://media/external/images/media/456"),
        )
        assertFalse(PhotoPickerFallback.isSystemPickerUri("file:///sdcard/DCIM/a.jpg"))
    }

    @Test
    fun toleratesCaseAndWhitespace() {
        assertTrue(
            PhotoPickerFallback.isSystemPickerUri("  CONTENT://MEDIA/PICKER/0/x/media/7  "),
        )
    }

    @Test
    fun rejectsDegenerateInput() {
        assertFalse(PhotoPickerFallback.isSystemPickerUri(""))
        assertFalse(PhotoPickerFallback.isSystemPickerUri("content://"))
    }

    @Test
    fun requestFallbackIsFalseWithoutSubscribers() {
        // 没有界面订阅时不能吞掉错误：调用方要照常弹提示。
        assertFalse(
            PhotoPickerFallback.requestFallback(
                "content://media/picker/0/com.android.providers.media.photopicker/media/1",
            ),
        )
    }
}
