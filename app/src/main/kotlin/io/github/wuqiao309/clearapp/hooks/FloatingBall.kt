package io.github.wuqiao309.clearapp.hooks

import io.github.wuqiao309.clearapp.ClassResolver
import io.github.wuqiao309.clearapp.HookManager
import io.github.wuqiao309.clearapp.ModuleLog

/**
 * 悬浮球 / 悬浮窗。
 *
 * 番茄有好几套互不相干的悬浮球（继续看的、活动引流的、发帖的），各自由自己的开关决定要不要出现，
 * 所以按功能逐个关，而不是去拦 View 的创建 —— 后者会把正常界面一起误伤。
 *
 * 唯一没动的是听书的「边听边读」功能球（`ap3.w1`）：它是跳回阅读器继续听看的功能入口，不是引流
 * 组件，按需求保留。
 */
internal class FloatingBall(
    private val hooks: HookManager,
    private val resolver: ClassResolver,
    private val log: ModuleLog,
) {

    fun install() {
        hideKmpContinueBall()
        hideMainPageFloatWindows()
        hideGrowthFloatingBars()
        hidePendant()
        hideLegacyPendant()
        hideEditorBall()
    }

    /**
     * 老式挂件（`com.bytedance.ug.sdk.novel.pendant`，红果首页右侧那个竖排「一键领」）。
     *
     * 这套和上面 KMP 那套是两个独立的实现，得单独挂。全工程只有红果带它，番茄上取不到目标会跳过。
     *
     * 控制器是混淆名，**随版本变**（7.3.9 番茄 `r32.o` / 红果 `y32.o`，7.4.3 番茄 `m82.o` / 红果 `w42.o`）。
     * 不靠结构兜底，改为按候选名逐个试；命中形参表 `(ViewGroup, int, Context)` 的唯一方法即挂载点。
     * 升级改名时把新名字加进 [LEGACY_PENDANT_CANDIDATES] 即可，命中不到就跳过、不影响其它规则。
     */
    private fun hideLegacyPendant() {
        val attach = LEGACY_PENDANT_CANDIDATES.firstNotNullOfOrNull { cls ->
            resolver.findMethodByParams(cls, "android.view.ViewGroup", "int", "android.content.Context")
        }
        hooks.intercept("float-pendant-legacy-attach", attach) { chain ->
            log.info("屏蔽一键领挂件（挂载）")
            null
        }

        // 7.4.3 是 15 参，7.4.9 末尾多了一个混淆回调参数变成 16 参。
        val show = listOf(16, 15).firstNotNullOfOrNull {
            resolver.findMethodByArity(LEGACY_PENDANT_SERVICE, "tryShowFloatTips", it)
        }
        hooks.intercept("float-pendant-legacy-show", show) { chain ->
            log.info("屏蔽一键领挂件（入口）")
            null
        }
    }

    /**
     * 信息流右下角的发帖悬浮球（一个没文字的圆按钮）。
     *
     * 球自己那个类的名字每次升级都变（7.3.9 `dd5.o`、7.4.3 `sf5.m`），但**建球的辅助类**名字是可读的、
     * 稳定的，而它的 `b()` 返回的就是球本身 —— 所以从返回类型拿实际类，类名不用写死。
     *
     * 拿到类之后挂它自己的 alpha 开关（内部把 alpha 从 0 动到 1 或反过来），把入参改成 false 等于
     * 「不管谁想显示都当没说过」。只挂 `show()` 不够 —— 实测球是从别的路径直接调这个开关显示的。
     */
    private fun hideEditorBall() {
        val ballClass = resolver.findMethod(EDITOR_HELPER, "b")?.returnType
        val toggle = ballClass?.let { ball ->
            listOf("g", "i").firstNotNullOfOrNull { name ->
                runCatching { ball.getDeclaredMethod(name, Boolean::class.javaPrimitiveType) }
                    .getOrNull()
                    ?.also { it.isAccessible = true }
            }
        }
        hooks.intercept("float-editor-ball", toggle) { chain ->
            log.info("屏蔽发帖悬浮球")
            chain.proceed(arrayOf<Any?>(false))
        }
    }

    /**
     * 金币/福利挂件（UG SDK 的 pendant），常年漂在页面右下角。
     *
     * 挂载方法是它唯一的入口：宿主 ViewGroup 和 Compose 承载视图都在里面创建，不进去就什么都不会贴
     * 到界面上。方法名两个 app 不一样（番茄 `s`、红果 `t`），所以按参数表找。
     */
    private fun hidePendant() {
        // 方法名每个版本都在换（7.3.7 `s`、7.3.9 `s`/`t`、7.4.3 `v`、7.4.9 番茄 `u`/红果 `v`），所以名字只是快路径；
        // 真兜底是按形参表找 —— 这个类里 (ViewGroup, int, Context) 只有挂载这一个方法。
        val attach = resolver.findMethodAnyName(
            PENDANT,
            listOf("s", "t", "v"),
            "android.view.ViewGroup", "int", "android.content.Context",
        ) ?: resolver.findMethodByParams(
            PENDANT,
            "android.view.ViewGroup", "int", "android.content.Context",
        )
        hooks.intercept("float-pendant-attach", attach) { chain ->
            log.info("屏蔽金币挂件")
            null
        }
    }

    /** 继续看悬浮球（KMP 版，会把自己塞进 Activity 的 content 里）。 */
    private fun hideKmpContinueBall() {
        // 挂载方法 7.3.9 `j(Context)`、7.4.3 `g(Context)`、7.4.9 番茄 `d(Context)`/红果 `j(Context)`；
        // 这个类里只有这一个吃 Context 的方法。
        hooks.intercept(
            "float-kmp-continue-attach",
            resolver.findMethodByParams(CONTINUE_BALL, "android.content.Context"),
        ) { chain ->
            log.info("屏蔽继续看悬浮球")
            null
        }
        // 「是否在显示」的开关：无参、返回 boolean。番茄叫 `o`、红果叫 `n`（都在 onDestroy 前一位，
        // 两个 app 的混淆错位是稳定的）。加候选名而不是写死，免得下次只换一个 app 的名字。
        hooks.replaceBoolean(
            "float-kmp-continue-showing",
            resolver.findMethodAnyName(CONTINUE_BALL, listOf("o", "n")),
            false,
        )
    }

    /** 主页面上的「继续看」悬浮窗（旧实现）。 */
    private fun hideMainPageFloatWindows() {
        hooks.intercept("float-main-page-show", resolver.findMethod(MAIN_HELPER, "h", "android.app.Activity")) { chain ->
            log.info("屏蔽主页面悬浮窗")
            null
        }
    }

    /** 冷启后的增长类悬浮条（提现、漫画引导、节日引导）。 */
    private fun hideGrowthFloatingBars() {
        GROWTH_ENTRIES.forEach { entry ->
            hooks.intercept("float-growth-$entry", resolver.findMethod(GROWTH, entry)) { chain ->
                log.info("屏蔽增长悬浮条：$entry")
                null
            }
        }
    }

    private companion object {
        const val CONTINUE_BALL = "com.dragon.read.kmp.bookmall.floatview.FloatViewShowManager"
        const val MAIN_HELPER = "com.dragon.read.pages.main.z"
        const val GROWTH = "com.dragon.read.polaris.cold.start.l"
        const val PENDANT = "com.bytedance.ug.sdk.kmp.novel.pendant.manager.PendantController"
        const val LEGACY_PENDANT_SERVICE = "com.bytedance.ug.sdk.novel.pendant.PendantFloatTipsServiceImpl"

        /** 老式挂件的控制器（混淆名，随版本变）：7.3.9 `r32.o`/`y32.o`、7.4.3 `m82.o`/`w42.o`、7.4.9 番茄 `y92.o`/红果 `g62.o`。 */
        val LEGACY_PENDANT_CANDIDATES = listOf("y92.o", "g62.o", "m82.o", "w42.o", "y32.o", "r32.o")

        /** 发帖球的创建者。球自己的类名每次都变，但这个辅助类名可读、稳定。 */
        const val EDITOR_HELPER = "com.dragon.read.social.pagehelper.editor.CommunityInfiniteEditorHelper"

        val GROWTH_ENTRIES = listOf(
            "tryShowLowTakeCashFloatingView",
            // 7.4.3 起宿主把「漫画 7 天引导」「节日漫画引导」整个功能删了；
            // 7.4.9 起 `m()` 入口也消失，只保留仍然存在的提现悬浮条入口。
        )
    }
}
