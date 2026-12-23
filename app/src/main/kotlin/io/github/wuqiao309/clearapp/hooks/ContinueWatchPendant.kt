package io.github.wuqiao309.clearapp.hooks

import io.github.wuqiao309.clearapp.ClassResolver
import io.github.wuqiao309.clearapp.HookManager
import io.github.wuqiao309.clearapp.ModuleLog

/**
 * 番茄书城左边缘贴边的「继续观看」短剧挂件（不是小说「继续看」悬浮球）。
 *
 * 74932 真机 UI 证据：id `ffm` 的 ViewGroup 贴左边缘，内含 `TextView(id/b) = "继续观看"`，
 * 点开跳到上次看的短剧。静态证据：`sp6.e0`（`<init>` 里 LogHelper tag 为 `VideoPendantManager`）
 * 的 `e(Activity, RecentReadModel, boolean)` 即 `tryAttachPendantToPage` —— 方法内创建
 * `sp6.y` 挂件视图、`sp6.q` 控制布局并设置点击监听，日志含「ContinueWatchPendant」、
 * 「短剧数据有效且挂件成功挂载」。同一方法也是「挂件管理器仍处于用户关闭状态」这道闸所在，
 * 所以吞掉挂载入口即可让挂件整个不出现，而不会动到短剧正片、播放器等其它链路。
 *
 * 红果 74932 全量 DEX 索引中不存在 `sp6.e0`，因此这条规则只装在番茄上。
 */
internal class ContinueWatchPendant(
    private val hooks: HookManager,
    private val resolver: ClassResolver,
    private val log: ModuleLog,
) {
    fun install() {
        val attach = resolver.findMethodByParams(
            VIDEO_PENDANT_MANAGER,
            "android.app.Activity",
            "com.dragon.read.pages.bookmall.model.RecentReadModel",
            "boolean",
        )
        hooks.intercept("continue-watch-pendant-attach", attach) { chain ->
            log.info("屏蔽继续观看短剧挂件")
            null
        }
    }

    private companion object {
        const val VIDEO_PENDANT_MANAGER = "sp6.e0"
    }
}
