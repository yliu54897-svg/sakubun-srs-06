package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.Calendar
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong

// ============================================================
// 作文知識 SRS — 第六課 文章の種類・エッセイ (Android 原生版)
// 零第三方依赖(仅使用 Android SDK + Jetpack Compose Material 3)
// 内置 37 张第六课原子卡 / 改良版 SM-2 / 双段筛选(解决「技法」重名) /
// 例文・例文訳展示 / 30 步撤销 / 自由复习模式 / 多引擎日语 TTS /
// 完全离线 CSV & Anki .txt 双向无损读写
// ============================================================

private const val APP_TITLE_SHORT = "作文知識 SRS — 第六課 エッセイ"
private const val LESSON_FULL = "第六課 文章の種類・エッセイ"
private const val PREFS_NAME = "jw_srs06_prefs"
private const val KEY_META = "jw_srs06_meta_v2"
private const val KEY_SCHED_PREFIX = "jw_srs06_sched_"

private const val MIN_MS = 60_000L
private const val DAY_MS = 24L * 60L * 60L * 1000L
private val LEARN_STEPS = longArrayOf(1L * MIN_MS, 10L * MIN_MS)
private const val LEARN_AHEAD_MS = 20L * MIN_MS
private val REQUIRED_CSV_COLS = listOf("項目", "カテゴリ", "タイプ", "表面", "裏面", "ヒント", "例文", "例文訳", "タグ")
private val QUOTES = listOf(
    "継続は力なり。",
    "塵も積もれば山となる。",
    "学びて時にこれを習う、また説ばしからずや。",
    "石の上にも三年。",
    "千里の道も一歩から。",
    "徳は孤ならず、必ず隣有り。"
)

// 和风调色板(与网页版完全统一)
private val ColPaper = Color(0xFFEEF0EA)
private val ColPanel = Color(0xFFFBFBF7)
private val ColInk = Color(0xFF1E2328)
private val ColSoft = Color(0xFF616A72)
private val ColAi = Color(0xFF25607F)
private val ColAiSoft = Color(0xFFE3EEF3)
private val ColShu = Color(0xFFB03A2E)
private val ColDai = Color(0xFFC8811F)
private val ColMidori = Color(0xFF3D7F5C)
private val ColMurasaki = Color(0xFF6A5A95)
private val ColMurasakiSoft = Color(0xFFEFEAF7)
private val ColLine = Color(0xFFD5D8CE)
private val ColExBg = Color(0xFFF4EFE2)
private val ColWhite = Color(0xFFFFFFFF)

// ===== 数据模型 =====
data class SrsCard(
    val item: String,
    val category: String,
    val type: String,
    val front: String,
    val back: String,
    val hint: String = "",
    val example: String = "",
    val exampleZh: String = "",
    val tags: String = "",
    val key: String = ""
)

data class CardSched(
    val st: String = "new", // new, lrn, relrn, rev
    val step: Int = 0,
    val ease: Double = 2.5,
    val ivl: Double = 0.0,
    val due: Long = 0L,
    val reps: Int = 0,
    val lapses: Int = 0
)

data class SessionStat(
    val again: Int = 0,
    val hard: Int = 0,
    val good: Int = 0,
    val easy: Int = 0,
    val reviewed: Int = 0
)

data class UndoSnapshot(
    val cramMode: Boolean,
    val card: SrsCard,
    val key: String,
    val prevState: CardSched,
    val prevSession: SessionStat,
    val prevCramQueue: List<SrsCard>?
)

data class IntervalPreview(
    val again: Long,
    val hard: Long,
    val good: Long,
    val easy: Long
)

data class TtsSettings(
    val enginePkg: String = "",
    val voiceName: String = "",
    val rate: Float = 0.95f,
    val autoSpeak: Boolean = false
)

data class TtsEngineOption(
    val packageName: String,
    val label: String
)

data class DialogConfig(
    val title: String,
    val message: String,
    val confirmMode: Boolean = false,
    val danger: Boolean = false,
    val okLabel: String = "OK",
    val onConfirm: (() -> Unit)? = null
)

enum class SrsIcon {
    SEED, ROTATE, CHECK, UNDO, VOLUME, IMPORT, EXPORT, CSV, INFO,
    LAYERS, FOLDER, SHAPES, CHEVRON_DOWN, CHEVRON_UP, BULB, EYE, REDO, TRASH, PLAY, SETTINGS
}

// ===== 内置第六课 37 张原子卡 =====
private fun buildDefaultDeckLesson6(): List<SrsCard> = assignCardKeys(
    listOf(
        SrsCard("エッセイ", "概念", "定義", "エッセイとは、どのような文章か。", "極めて個人的な経験を素材とし、そこから大きなテーマについて考察を行い、自分の考えを述べる文章。", "「経験」と「考察」の二語を必ず入れて答える。", "エッセイは自分を表現する文章であると同時に、他者と心を通わせる文章でもある。", "随笔既是表达自我的文章,也是与他人心意相通的文章。", "第六課 概念 定義"),
        SrsCard("エッセイ", "概念", "逆引", "個人的な経験から大きなテーマを考察し、自分の考えを述べる文章を何というか。", "エッセイ(エッセー、エセーとも表記する)。", "カタカナ表記は三通りある。", "", "", "第六課 概念 逆引"),
        SrsCard("エッセイ", "概念", "定義", "エッセイに、論文のような厳密な論理性は必要か。", "必要ない。ただし作者の視点と工夫によって、読み手に共感や発見を与える力を持つ。", "「不要」だけで終わらせず、その代わりに何を持つかまで答える。", "", "", "第六課 概念 定義"),
        SrsCard("随筆", "概念", "定義", "随筆とは、どのような文章か。", "自分の感じたことや経験したことを、筆の赴くままに書き綴る性格の強い文章。", "「筆の赴くまま」がキーワード。", "", "", "第六課 概念 定義"),
        SrsCard("エッセイと随筆", "概念", "弁別", "エッセイと随筆は、厳密にはどう違うか。", "随筆は思いついたものを書いていく性格が強い。エッセイは随筆と比べ、個人的な経験を通して考えたこと(考察)の記述が重視される。", "違いの軸は「考察の比重」。", "", "", "第六課 概念 弁別"),
        SrsCard("日本三大随筆", "概念", "逆引", "日本三大随筆とされる三作品と、その作者は。", "『枕草子』(清少納言)・『方丈記』(鴨長明)・『徒然草』(吉田兼好)。", "平安中期・鎌倉初期・鎌倉後期の順。", "", "", "第六課 概念 逆引"),
        SrsCard("エッセイの起源", "概念", "定義", "エッセイという語の起源は。", "十六世紀モンテーニュの『随想録』を起源とする説が定説で、フランス語 essayer(試みる)の名詞形「エセー」に由来する。", "「試みる」という語義がヒント。", "", "", "第六課 概念 定義"),
        SrsCard("エッセイの広がり", "概念", "定義", "現代において、エッセイはどこまで広がっているか。", "英語圏の personal essay のように一般の人も書く「開かれた表現の場」であり、ブログやSNSの文章も広義のデジタル・エッセイとみなせる。", "紙媒体に限らない。", "エッセイは、専門家でなくても書ける「開かれた表現の場」として機能している。", "随笔作为即使非专家也能书写的「开放表达场域」发挥着作用。", "第六課 概念 定義"),
        SrsCard("経験", "構成要素", "定義", "エッセイにおける「経験」の書き方で大切なことは。", "自分の面白い経験を題材にし、生き生きと読み手に伝えること。淡々と振り返るのではなく、その時どう感じたか、どのような言葉で綴るかをよく吟味する。", "「何を書くか」だけでなく「どう書くか」。", "", "", "第六課 構成要素 定義"),
        SrsCard("経験", "構成要素", "定義", "直接体験していない、見聞きした内容もエッセイの「経験」になるか。", "なる。自分の見聞きした内容も「経験」として書くことができる。", "モデル文では男性アイドルの旅の話が該当する。", "自分の見聞きした内容も「経験」として書くことができる。", "自己所见所闻的内容也可以作为「经验」来写。", "第六課 構成要素 定義"),
        SrsCard("感想", "構成要素", "定義", "エッセイにおける「感想」とは何か。", "その経験について思ったこと。個人の感情にとどまる反応で、普遍的なテーマへの問いには進まない。", "考察の一歩手前。", "", "", "第六課 構成要素 定義"),
        SrsCard("考察", "構成要素", "定義", "エッセイにおける「考察」とは何か。", "その経験からある大きなテーマについて考え、そのことについて自分の答えを出すこと。", "「テーマ」と「自分の答え」の二語で答える。", "", "", "第六課 構成要素 定義"),
        SrsCard("感想と考察", "構成要素", "弁別", "「感想」と「考察」はどう違うか。例を挙げて説明せよ。", "経験について思ったことが感想、その経験から大きなテーマを考え自分の答えを出すのが考察。例: 道に迷う外国人を助けた(経験)→人を助けると気持ちがいい(感想)→なぜ人は人を助けずにはいられないのか(考察のテーマ)→なぜならば……(自分の答え)。", "課文の外国人の例で確認する。", "", "", "第六課 構成要素 弁別"),
        SrsCard("感想と考察", "構成要素", "弁別", "「人を助けると気持ちがいいと思った」は感想か、考察か。", "感想。個人の情緒的反応にとどまり、テーマへの問いと答えになっていない。", "問いの形になっているかで見分ける。", "", "", "第六課 構成要素 弁別"),
        SrsCard("感想と考察", "構成要素", "弁別", "「なぜ、人は人を助けずにはいられないのか」は感想か、考察か。", "考察(のテーマ提出)。経験からより大きな問いを立てている。", "「なぜ～のか」の形。", "", "", "第六課 構成要素 弁別"),
        SrsCard("エッセイの必須要素", "構成要素", "定義", "エッセイに必ず入れなければならない二つの要素は。", "自分の経験と、そこから考えた大きなテーマについての考察。", "構成は自由でも、この二つは欠かせない。", "", "", "第六課 構成要素 定義"),
        SrsCard("構成①", "構成型", "順序", "構成①(経験先行型)の四段階を順に述べよ。", "自分の経験 → その経験についての感想 → 考察のテーマを提出 → 考察。", "書き慣れないうちはこの型が書きやすい。", "", "", "第六課 構成型 順序"),
        SrsCard("構成②", "構成型", "順序", "構成②(テーマ先行型)の四段階を順に述べよ。", "考察のテーマを提出 → 自分の経験 → その経験についての感想 → 考察。", "主張を先に示す型。", "", "", "第六課 構成型 順序"),
        SrsCard("構成①と構成②", "構成型", "弁別", "構成①と構成②の違いは。", "テーマ提出の位置。構成①は経験から書き起こして後にテーマを提出し、構成②は先にテーマを掲げてから経験を示す。", "並べ替えの軸は「テーマをどこに置くか」。", "", "", "第六課 構成型 弁別"),
        SrsCard("形式の自由", "構成型", "定義", "エッセイに「序破急」「起承転結」を用いてもよいか。", "よい。エッセイの形式は比較的自由で、これらの型でも他の形でも構わない。ただし経験と考察は必ず含める。", "自由だが例外が一つある。", "", "", "第六課 構成型 定義"),
        SrsCard("「男の旅」の構成", "構成型", "順序", "モデル文「男の旅」は、どのような順に展開しているか。", "筆者の過去の経験(高校時代の友人との会話)→ 見聞きしたこと(アイドルのルート66走破)→ 友人の変化への感想 → 考察(苛酷な環境への旅の意味とは)→ 結び。", "経験が二種類ある点に注目。", "", "", "第六課 構成型 順序"),
        SrsCard("簡潔な書き出し", "技法", "技法", "書き出しをあえて簡潔にし、情報量を抑えるのはなぜか。", "読者の「知りたい」という気持ちを喚起するため。", "「男の旅」の冒頭一文がその例。", "高校時代のことだ。", "那是高中时代的事。", "第六課 技法 技法"),
        SrsCard("簡潔な書き出し", "技法", "穴埋", "「男の旅」の書き出し: 「(　　　　)のことだ。」", "高校時代", "たった一文、九文字の書き出し。", "", "", "第六課 技法 穴埋"),
        SrsCard("感情の描写", "技法", "技法", "経験を書く際、事実に加えて何を書くと生きた文章になるか。", "その時の自分の感情。どう感じたかを添えることで経験が読み手に伝わる。", "「私には理解できなかった」のような一文。", "せっかくの休みに、虫のいっぱいいるところに行くなんて、休みの意味がなくなると思った。", "难得的假期竟去满是虫子的地方,我觉得假期就失去意义了。", "第六課 技法 技法"),
        SrsCard("問題提起", "技法", "技法", "経験の記述から考察へ移るとき、どのような一文を置くか。", "「なぜ～のだろう」という問題提起の一文を置き、読者と共に考える姿勢を示す。", "考察への橋渡し。", "現代都市ではなく、条件の厳しいところになぜ人は行くのだろう。", "人为何不去现代都市,偏往条件严苛之地呢。", "第六課 技法 技法"),
        SrsCard("問題提起", "技法", "穴埋", "考察への橋渡し: 「現代都市ではなく、条件の厳しいところに(　　　　)人は行くのだろう。」", "なぜ", "問いの形をつくる副詞。", "", "", "第六課 技法 穴埋"),
        SrsCard("会話文の活用", "技法", "技法", "登場人物の発話をそのまま「」で示すと、どのような効果があるか。", "場面に臨場感と説得力が生まれ、経験がその場のものとして立ち上がる。", "「男の旅だ。」「いただきます」のない国での一言。", "シェリーナが言った。「私たちは家庭の経済的な理由から、家で朝食をとることができないの。」", "谢丽娜说:「我们因家庭经济原因,在家吃不上早饭。」", "第六課 技法 技法"),
        SrsCard("変化の描写", "技法", "技法", "「男の旅」で、筆者は友人の何を描写して考察につなげたか。", "旅から戻った友人の変化。物事に動じず堂々と振る舞い、受け答えもはきはきしていたという描写。", "人が変わったことを具体的な様子で書く。", "", "", "第六課 技法 技法"),
        SrsCard("結びの工夫", "技法", "技法", "「男の旅」の結びで、筆者はどのように締めくくっているか。", "自分はまだ決心がつかないと正直に認めつつ、「将来息子ができたら男の旅をさせよう」と一つの決意を示して結んでいる。", "結論を出しきらない誠実さも結びになる。", "", "", "第六課 技法 技法"),
        SrsCard("「いただきます」のない国で", "モデル文", "順序", "モデル文「いただきます」のない国での構成を、段落に沿って述べよ。", "第①段落=書き出し(背景の紹介:交換留学)→ 第②〜④段落=経験(シェリーナたちの生活状態)→ 第⑤〜⑦段落=筆者の考えと感想、そして考察 → 第⑧段落=結び(ありがたい気持ちをこめた言葉)。", "四つの部分に分かれる。", "", "", "第六課 モデル文 順序"),
        SrsCard("「いただきます」のない国で", "モデル文", "定義", "モデル文で「私」が考察したテーマは何か。", "食べ物を得られることの有り難さ、すなわち「命を頂いて命を繋いでいる」という食本来の意味。", "飽食の国で育った自分との対比から生まれた問い。", "", "", "第六課 モデル文 定義"),
        SrsCard("常体", "文体", "定義", "エッセイの課題作文で求められる文体は。", "常体(だ・である調)。一篇の中で敬体(です・ます)と混在させない。", "文末の統一が採点対象になる。", "私も強くなりたい。しかし、まだ決心はついていない。", "我也想变强。然而,还没有下定决心。", "第六課 文体 定義"),
        SrsCard("常体", "文体", "産出", "次を常体に直せ。「これは大切なことだと思います。」", "これは大切なことだと思う。", "文末だけを変える。", "", "", "第六課 文体 産出"),
        SrsCard("推敲の観点", "推敲", "定義", "エッセイを推敲するとき、何の均衡を確かめるか。", "経験・感想・考察の三者の均衡。説明的になりすぎず、感想ばかりでまとまりを欠くこともないかを点検する。", "導入で林さんが悩んだ二つの失敗。", "", "", "第六課 推敲 定義"),
        SrsCard("推敲の観点", "推敲", "産出", "「先日、駅で困っている人を助けた。うれしかった。」をエッセイらしくするには、何を足すか。", "考察を足す。例: 「なぜ人は見知らぬ他者に手を差し伸べるのだろう。それは、他者の困難に自分を重ねる想像力が働くからではないか。」", "感想で終わっている点が問題。", "", "", "第六課 推敲 産出"),
        SrsCard("経験の描写", "技法", "産出", "次に続けて、その時の情景と感情を一文で書け。「その日の光景が忘れられない。」", "参考: その日の光景が忘れられない。窓から差す朝日の中で、祖母が静かに茶をいれていたのだ。", "情景+感情の二層で書く。", "", "", "第六課 技法 産出"),
        SrsCard("考察への展開", "構成要素", "産出", "次の経験から考察のテーマを立てよ。「留学先で、家で朝食をとれない同級生に出会った。」", "参考: 私たちにとって食べ物とは何なのか。当たり前に食べられることは、なぜ有り難いのか。", "「なぜ～のか」の形にする。", "", "", "第六課 構成要素 産出")
    )
)

// ===== 卡片 Key 分配与指纹 =====
private fun assignCardKeys(rows: List<SrsCard>): List<SrsCard> {
    val seen = HashMap<String, Int>()
    return rows.map { r ->
        val base = r.front.trim()
        val count = (seen[base] ?: 0) + 1
        seen[base] = count
        val k = if (count == 1) base else "$base#$count"
        r.copy(key = k)
    }
}

private fun deckFingerprint(deck: List<SrsCard>): String {
    val s = deck.joinToString("|") { it.key.ifEmpty { it.front } }
    var h = 0
    for (ch in s) {
        h = (h * 31 + ch.code)
    }
    return h.toString()
}

// ===== 午前 4:00 切日计算与 SM-2 调度 =====
private fun studyDayStart(ts: Long): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = ts
        set(Calendar.HOUR_OF_DAY, 4)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    if (ts < cal.timeInMillis) {
        cal.add(Calendar.DAY_OF_MONTH, -1)
    }
    return cal.timeInMillis
}

private fun dueAfterDays(days: Double, nowMs: Long = System.currentTimeMillis()): Long {
    val d = max(1L, days.roundToLong())
    return studyDayStart(nowMs) + d * DAY_MS
}

private fun fmtIvl(ms: Long): String {
    if (ms < 60L * MIN_MS) {
        return "${max(1L, (ms.toDouble() / MIN_MS).roundToLong())}分"
    }
    if (ms < DAY_MS) {
        return "${(ms.toDouble() / (60L * MIN_MS)).roundToLong()}時間"
    }
    val d = ms.toDouble() / DAY_MS
    if (d < 30.0) return "${d.roundToLong()}日"
    if (d < 365.0) return String.format(Locale.US, "%.1fか月", d / 30.0)
    return String.format(Locale.US, "%.1f年", d / 365.0)
}

private fun previewIntervals(s: CardSched): IntervalPreview {
    return when (s.st) {
        "rev" -> {
            val again = LEARN_STEPS[0]
            val hard = max(DAY_MS, (s.ivl * 1.2).roundToLong() * DAY_MS)
            val good = max(DAY_MS, (s.ivl * s.ease).roundToLong() * DAY_MS)
            val easy = max(good + DAY_MS, (s.ivl * s.ease * 1.3).roundToLong() * DAY_MS)
            IntervalPreview(again, hard, good, easy)
        }
        "relrn" -> {
            val gradDays = max(1L, s.ivl.roundToLong())
            val again = LEARN_STEPS[0]
            val hard = if (s.step == 0 && LEARN_STEPS.size > 1) {
                ((LEARN_STEPS[0] + LEARN_STEPS[1]) / 2.0).roundToLong()
            } else {
                LEARN_STEPS[s.step.coerceIn(0, LEARN_STEPS.lastIndex)]
            }
            val good = if (s.step + 1 < LEARN_STEPS.size) LEARN_STEPS[s.step + 1] else gradDays * DAY_MS
            val easy = max(gradDays + 1L, 4L) * DAY_MS
            IntervalPreview(again, hard, good, easy)
        }
        else -> {
            val again = LEARN_STEPS[0]
            val hard = if (s.step == 0 && LEARN_STEPS.size > 1) {
                ((LEARN_STEPS[0] + LEARN_STEPS[1]) / 2.0).roundToLong()
            } else {
                LEARN_STEPS[s.step.coerceIn(0, LEARN_STEPS.lastIndex)]
            }
            val good = if (s.step + 1 < LEARN_STEPS.size) LEARN_STEPS[s.step + 1] else DAY_MS
            val easy = 4L * DAY_MS
            IntervalPreview(again, hard, good, easy)
        }
    }
}

private fun applyGrade(s: CardSched, g: String, nowMs: Long = System.currentTimeMillis()): CardSched {
    val p = previewIntervals(s)
    return when (s.st) {
        "rev" -> {
            if (g == "again") {
                s.copy(
                    lapses = s.lapses + 1,
                    ease = max(1.3, s.ease - 0.2),
                    st = "relrn",
                    step = 0,
                    ivl = max(1.0, (s.ivl * 0.5).roundToLong().toDouble()),
                    due = nowMs + LEARN_STEPS[0]
                )
            } else {
                val newEase = when (g) {
                    "hard" -> max(1.3, s.ease - 0.15)
                    "easy" -> s.ease + 0.15
                    else -> s.ease
                }
                val ms = when (g) {
                    "hard" -> p.hard
                    "easy" -> p.easy
                    else -> p.good
                }
                val days = max(1L, (ms.toDouble() / DAY_MS).roundToLong()).toDouble()
                s.copy(
                    ease = newEase,
                    ivl = days,
                    due = dueAfterDays(days, nowMs),
                    reps = s.reps + 1
                )
            }
        }
        "relrn" -> {
            when (g) {
                "again" -> s.copy(step = 0, due = nowMs + LEARN_STEPS[0])
                "hard" -> s.copy(due = nowMs + p.hard)
                "good" -> {
                    if (s.step + 1 < LEARN_STEPS.size) {
                        val ns = s.step + 1
                        s.copy(step = ns, due = nowMs + LEARN_STEPS[ns])
                    } else {
                        val days = max(1L, s.ivl.roundToLong()).toDouble()
                        s.copy(st = "rev", ivl = days, due = dueAfterDays(days, nowMs), reps = s.reps + 1)
                    }
                }
                else -> {
                    val days = max(s.ivl.roundToLong() + 1L, 4L).toDouble()
                    s.copy(st = "rev", ivl = days, due = dueAfterDays(days, nowMs), reps = s.reps + 1)
                }
            }
        }
        else -> {
            when (g) {
                "again" -> s.copy(st = "lrn", step = 0, due = nowMs + LEARN_STEPS[0])
                "hard" -> s.copy(st = "lrn", due = nowMs + p.hard)
                "good" -> {
                    if (s.step + 1 < LEARN_STEPS.size) {
                        val ns = s.step + 1
                        s.copy(st = "lrn", step = ns, due = nowMs + LEARN_STEPS[ns])
                    } else {
                        s.copy(st = "rev", ivl = 1.0, due = dueAfterDays(1.0, nowMs), reps = s.reps + 1)
                    }
                }
                else -> s.copy(st = "rev", ivl = 4.0, due = dueAfterDays(4.0, nowMs), reps = s.reps + 1)
            }
        }
    }
}

// ===== 本地持久化 (SharedPreferences + org.json) =====
private object SrsStorage {
    fun saveSched(ctx: Context, fp: String, sched: Map<String, CardSched>) {
        try {
            val obj = JSONObject()
            for ((k, v) in sched) {
                obj.put(k, JSONObject().apply {
                    put("st", v.st)
                    put("step", v.step)
                    put("ease", v.ease)
                    put("ivl", v.ivl)
                    put("due", v.due)
                    put("reps", v.reps)
                    put("lapses", v.lapses)
                })
            }
            ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(KEY_SCHED_PREFIX + fp, obj.toString()).apply()
        } catch (_: Exception) {
        }
    }

    fun loadSched(ctx: Context, fp: String): Map<String, CardSched> {
        val out = HashMap<String, CardSched>()
        try {
            val raw = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_SCHED_PREFIX + fp, null) ?: return out
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val o = obj.optJSONObject(k) ?: continue
                out[k] = CardSched(
                    st = o.optString("st", "new"),
                    step = o.optInt("step", 0),
                    ease = o.optDouble("ease", 2.5),
                    ivl = o.optDouble("ivl", 0.0),
                    due = o.optLong("due", 0L),
                    reps = o.optInt("reps", 0),
                    lapses = o.optInt("lapses", 0)
                )
            }
        } catch (_: Exception) {
        }
        return out
    }

    fun clearSched(ctx: Context, fp: String) {
        try {
            ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().remove(KEY_SCHED_PREFIX + fp).apply()
        } catch (_: Exception) {
        }
    }

    fun saveMeta(
        ctx: Context,
        tts: TtsSettings,
        fCat: String,
        fTyp: String,
        isCustomDeck: Boolean,
        deckLabel: String,
        deck: List<SrsCard>
    ) {
        try {
            val root = JSONObject().apply {
                put("tts", JSONObject().apply {
                    put("enginePkg", tts.enginePkg)
                    put("voiceName", tts.voiceName)
                    put("rate", tts.rate.toDouble())
                    put("autoSpeak", tts.autoSpeak)
                })
                put("fCat", fCat)
                put("fTyp", fTyp)
                put("isCustomDeck", isCustomDeck)
                if (isCustomDeck) {
                    val arr = JSONArray()
                    for (c in deck) {
                        arr.put(JSONObject().apply {
                            put("項目", c.item)
                            put("カテゴリ", c.category)
                            put("タイプ", c.type)
                            put("表面", c.front)
                            put("裏面", c.back)
                            put("ヒント", c.hint)
                            put("例文", c.example)
                            put("例文訳", c.exampleZh)
                            put("タグ", c.tags)
                        })
                    }
                    put("customDeck", JSONObject().apply {
                        put("label", deckLabel)
                        put("rows", arr)
                    })
                }
            }
            ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(KEY_META, root.toString()).apply()
        } catch (_: Exception) {
        }
    }

    data class LoadedMeta(
        val tts: TtsSettings = TtsSettings(),
        val fCat: String = "all",
        val fTyp: String = "all",
        val isCustomDeck: Boolean = false,
        val customLabel: String = LESSON_FULL,
        val customRows: List<SrsCard> = emptyList()
    )

    fun loadMeta(ctx: Context): LoadedMeta {
        try {
            val raw = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_META, null) ?: return LoadedMeta()
            val root = JSONObject(raw)
            val t = root.optJSONObject("tts")
            val tts = if (t != null) {
                TtsSettings(
                    enginePkg = t.optString("enginePkg", ""),
                    voiceName = t.optString("voiceName", ""),
                    rate = t.optDouble("rate", 0.95).toFloat().coerceIn(0.5f, 1.5f),
                    autoSpeak = t.optBoolean("autoSpeak", false)
                )
            } else TtsSettings()
            val fCat = root.optString("fCat", "all")
            val fTyp = root.optString("fTyp", "all")
            val isCustom = root.optBoolean("isCustomDeck", false)
            var label = LESSON_FULL
            val rows = ArrayList<SrsCard>()
            if (isCustom) {
                val cd = root.optJSONObject("customDeck")
                if (cd != null) {
                    label = cd.optString("label", "取り込みデッキ")
                    val arr = cd.optJSONArray("rows")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            val front = o.optString("表面", "").trim()
                            val back = o.optString("裏面", "").trim()
                            if (front.isNotEmpty() && back.isNotEmpty()) {
                                rows.add(
                                    SrsCard(
                                        item = o.optString("項目", front.take(24)),
                                        category = o.optString("カテゴリ", "未分類"),
                                        type = o.optString("タイプ", "カード"),
                                        front = front,
                                        back = back,
                                        hint = o.optString("ヒント", ""),
                                        example = o.optString("例文", ""),
                                        exampleZh = o.optString("例文訳", ""),
                                        tags = o.optString("タグ", "")
                                    )
                                )
                            }
                        }
                    }
                }
            }
            return LoadedMeta(
                tts = tts,
                fCat = fCat,
                fTyp = fTyp,
                isCustomDeck = isCustom && rows.isNotEmpty(),
                customLabel = label,
                customRows = rows
            )
        } catch (_: Exception) {
            return LoadedMeta()
        }
    }
}

// ===== 内置 RFC 4180 CSV 解析器 =====
private data class CsvResult(val fields: List<String>, val rows: List<Map<String, String>>)

private fun parseCsv(text: String): CsvResult {
    val s = text.removePrefix("\uFEFF")
    val rows = ArrayList<List<String>>()
    var row = ArrayList<String>()
    val field = StringBuilder()
    var inQ = false
    var i = 0
    while (i < s.length) {
        val ch = s[i]
        if (inQ) {
            if (ch == '"') {
                if (i + 1 < s.length && s[i + 1] == '"') {
                    field.append('"')
                    i++
                } else {
                    inQ = false
                }
            } else {
                field.append(ch)
            }
        } else {
            when {
                ch == '"' && field.isEmpty() -> inQ = true
                ch == ',' -> {
                    row.add(field.toString())
                    field.clear()
                }
                ch == '\r' || ch == '\n' -> {
                    if (ch == '\r' && i + 1 < s.length && s[i + 1] == '\n') i++
                    row.add(field.toString())
                    field.clear()
                    if (row.any { it.trim().isNotEmpty() }) rows.add(row)
                    row = ArrayList()
                }
                else -> field.append(ch)
            }
        }
        i++
    }
    if (field.isNotEmpty() || row.isNotEmpty()) {
        row.add(field.toString())
        if (row.any { it.trim().isNotEmpty() }) rows.add(row)
    }
    if (rows.isEmpty()) return CsvResult(emptyList(), emptyList())
    val fields = rows[0].map { it.trim() }
    val data = ArrayList<Map<String, String>>()
    for (r in 1 until rows.size) {
        val cols = rows[r]
        val map = LinkedHashMap<String, String>()
        fields.forEachIndexed { idx, h ->
            map[h] = if (idx < cols.size) cols[idx] else ""
        }
        data.add(map)
    }
    return CsvResult(fields, data)
}

// ===== Anki .txt 安全解析与导出 (例文・例文訳双向无损往返) =====
private fun unescapeHtml(s: String): String {
    return s
        .replace("&nbsp;", " ")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&amp;", "&")
}

private fun htmlToPlain(s: String): String {
    val br = Regex("(?i)<br\\s*/?>")
    val blockEnd = Regex("(?i)</(?:div|p|li|tr)>")
    val tag = Regex("<[^>]+>")
    val text = s
        .replace(br, "\n")
        .replace(blockEnd, "\n")
        .replace(tag, "")
    return unescapeHtml(text)
        .replace("\r", "")
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()
}

private fun extractClassBlock(raw: String, className: String): Pair<String, String> {
    val regex = Regex(
        """(?is)<(?:span|div|p)\b[^>]*class\s*=\s*["'][^"']*\b$className\b[^"']*["'][^>]*>(.*?)</(?:span|div|p)>"""
    )
    val match = regex.find(raw) ?: return Pair("", raw)
    val extracted = htmlToPlain(match.groupValues[1])
    val remaining = raw.removeRange(match.range)
    return Pair(extracted, remaining)
}

private fun parseAnkiFront(raw: String): Pair<String, String> {
    val (clsHint, remain) = extractClassBlock(raw, "srs-hint")
    var hint = clsHint.replace(Regex("^\\s*ヒント[:：]\\s*"), "").trim()
    var text = htmlToPlain(remain)
    if (hint.isEmpty()) {
        val m = Regex("(?:^|\n)ヒント[:：]\\s*(.+)$").find(text)
        if (m != null) {
            hint = m.groupValues[1].trim()
            text = text.substring(0, m.range.first).trim()
        }
    }
    return Pair(text, hint)
}

private fun parseAnkiBack(raw: String): Triple<String, String, String> {
    val parts = raw.split(Regex("(?i)<hr\\s*/?>"))
    val back = htmlToPlain(parts.firstOrNull().orEmpty())
    var ex = ""
    var exZh = ""
    if (parts.size >= 2) {
        val rest = parts.drop(1).joinToString("\n")
        val (clsEx, afterEx) = extractClassBlock(rest, "srs-ex")
        val (clsZh, _) = extractClassBlock(afterEx, "srs-ex-zh")
        if (clsEx.isNotEmpty() || clsZh.isNotEmpty()) {
            ex = clsEx.trim()
            exZh = clsZh.trim()
        } else {
            val blockRegex = Regex("""(?is)<(?:div|p)\b[^>]*>(.*?)</(?:div|p)>""")
            val blocks = blockRegex.findAll(rest).map { htmlToPlain(it.groupValues[1]) }.filter { it.isNotEmpty() }.toList()
            if (blocks.size >= 2) {
                ex = blocks[0]
                exZh = blocks[1]
            } else {
                ex = htmlToPlain(rest)
            }
        }
    }
    return Triple(back, ex, exZh)
}

private data class AnkiImportResult(val deckName: String, val cards: List<SrsCard>)

private fun parseAnkiTxt(text: String): AnkiImportResult {
    val clean = text.removePrefix("\uFEFF")
    val lines = clean.split(Regex("\r?\n"))
    var deckName = ""
    var sep = "\t"
    var tagsCol = -1
    val metaCols = HashSet<Int>()
    val rows = ArrayList<SrsCard>()

    for (line in lines) {
        if (line.trim().isEmpty()) continue
        if (line.startsWith("#")) {
            val dm = Regex("^#deck:(.+)$", RegexOption.IGNORE_CASE).find(line)
            if (dm != null) {
                deckName = dm.groupValues[1].trim()
                continue
            }
            val sm = Regex("^#separator:(.+)$", RegexOption.IGNORE_CASE).find(line)
            if (sm != null) {
                sep = when (sm.groupValues[1].trim().lowercase(Locale.ROOT)) {
                    "tab", "\\t" -> "\t"
                    "comma" -> ","
                    "semicolon" -> ";"
                    "pipe" -> "|"
                    "colon" -> ":"
                    else -> "\t"
                }
                continue
            }
            val tm = Regex("^#tags column:(\\d+)$", RegexOption.IGNORE_CASE).find(line)
            if (tm != null) {
                tagsCol = (tm.groupValues[1].toIntOrNull() ?: 1) - 1
                metaCols.add(tagsCol)
                continue
            }
            val mm = Regex("^#(guid|notetype|deck) column:(\\d+)$", RegexOption.IGNORE_CASE).find(line)
            if (mm != null) {
                val idx = (mm.groupValues[2].toIntOrNull() ?: 1) - 1
                metaCols.add(idx)
                continue
            }
            continue
        }
        val cols = line.split(sep)
        val dataIdxs = ArrayList<Int>()
        for (i in cols.indices) {
            if (!metaCols.contains(i)) dataIdxs.add(i)
        }
        if (dataIdxs.size < 2) continue
        val rawFront = cols.getOrNull(dataIdxs[0]).orEmpty()
        val rawBack = cols.getOrNull(dataIdxs[1]).orEmpty()
        val rawTags = if (tagsCol >= 0) {
            cols.getOrNull(tagsCol).orEmpty()
        } else if (dataIdxs.size >= 3) {
            cols.getOrNull(dataIdxs[2]).orEmpty()
        } else ""

        val (front, hint) = parseAnkiFront(rawFront)
        val (back, ex, exZh) = parseAnkiBack(rawBack)
        if (front.isBlank() || back.isBlank()) continue

        val tags = rawTags.trim()
        val parts = tags.split(Regex("\\s+")).filter { it.isNotEmpty() }
        rows.add(
            SrsCard(
                item = front.lineSequence().firstOrNull().orEmpty().take(24),
                category = parts.getOrNull(1) ?: "未分類",
                type = parts.getOrNull(2) ?: "カード",
                front = front,
                back = back,
                hint = hint,
                example = ex,
                exampleZh = exZh,
                tags = tags.ifEmpty { "取り込み" }
            )
        )
    }
    return AnkiImportResult(deckName, rows)
}

private fun escapeHtml(s: String): String {
    return s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace(Regex("\r?\n"), "<br>")
}

private fun buildAnkiExportText(deckLabel: String, deck: List<SrsCard>): String {
    val sb = StringBuilder()
    sb.append("#separator:tab\n")
    sb.append("#html:true\n")
    sb.append("#notetype:Basic\n")
    sb.append("#deck:日本語作文::").append(deckLabel.ifBlank { "作文知識" }).append("\n")
    sb.append("#tags column:3\n")
    for (c in deck) {
        val front = buildString {
            append(escapeHtml(c.front))
            if (c.hint.isNotBlank()) {
                append("""<br><span class="srs-hint" style="color:#888;font-size:0.85em;">ヒント: """)
                append(escapeHtml(c.hint))
                append("</span>")
            }
        }
        val back = buildString {
            append(escapeHtml(c.back))
            if (c.example.isNotBlank()) {
                append("""<hr><div class="srs-ex" style="font-family:serif;">""")
                append(escapeHtml(c.example))
                append("</div>")
                if (c.exampleZh.isNotBlank()) {
                    append("""<div class="srs-ex-zh" style="color:#888;font-size:0.85em;">""")
                    append(escapeHtml(c.exampleZh))
                    append("</div>")
                }
            }
        }
        val tags = c.tags.ifBlank { "作文知識" }.replace(Regex("[\t\r\n]+"), " ").trim()
        sb.append(front.replace("\t", " "))
            .append('\t')
            .append(back.replace("\t", " "))
            .append('\t')
            .append(tags.replace("\t", " "))
            .append('\n')
    }
    return sb.toString()
}

// ===== 主 Activity =====
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = ColAi,
                    background = ColPaper,
                    surface = ColPanel,
                    onSurface = ColInk,
                    onBackground = ColInk
                )
            ) {
                SakubunSrsLesson6App()
            }
        }
    }
}

// ===== 自定义矢量图标(零依赖 Canvas 绘制，取込 ↑ / 書出 ↓ 已统一) =====
@Composable
private fun VectorIcon(
    icon: SrsIcon,
    tint: Color,
    modifier: Modifier = Modifier.size(18.dp),
    strokeWidth: Dp = 1.9.dp
) {
    Canvas(modifier = modifier) {
        val sw = strokeWidth.toPx()
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val w = size.width
        val h = size.height
        fun x(v: Float) = v / 24f * w
        fun y(v: Float) = v / 24f * h
        fun pt(vx: Float, vy: Float) = Offset(x(vx), y(vy))

        when (icon) {
            SrsIcon.SEED -> {
                drawLine(tint, pt(12f, 21f), pt(12f, 12f), sw, StrokeCap.Round)
                val p1 = Path().apply {
                    moveTo(x(12f), y(12f))
                    cubicTo(x(12f), y(7f), x(7.5f), y(4f), x(3f), y(4f))
                    cubicTo(x(3f), y(8.5f), x(6f), y(12f), x(12f), y(12f))
                    close()
                }
                val p2 = Path().apply {
                    moveTo(x(12f), y(14f))
                    cubicTo(x(12f), y(9.5f), x(16f), y(6.5f), x(21f), y(6.5f))
                    cubicTo(x(21f), y(11f), x(17.8f), y(14f), x(12f), y(14f))
                    close()
                }
                drawPath(p1, tint, style = stroke)
                drawPath(p2, tint, style = stroke)
            }
            SrsIcon.ROTATE -> {
                drawArc(
                    color = tint,
                    startAngle = 0f,
                    sweepAngle = 310f,
                    useCenter = false,
                    topLeft = Offset(x(3f), y(3f)),
                    size = Size(x(18f), y(18f)),
                    style = stroke
                )
                val arrow = Path().apply {
                    moveTo(x(21f), y(3f))
                    lineTo(x(21f), y(9f))
                    lineTo(x(15f), y(9f))
                }
                drawPath(arrow, tint, style = stroke)
            }
            SrsIcon.CHECK -> {
                val p = Path().apply {
                    moveTo(x(4.5f), y(12.5f))
                    lineTo(x(9.5f), y(17.5f))
                    lineTo(x(19.5f), y(6.5f))
                }
                drawPath(p, tint, style = stroke)
            }
            SrsIcon.UNDO -> {
                val arrow = Path().apply {
                    moveTo(x(9f), y(14f))
                    lineTo(x(4f), y(9f))
                    lineTo(x(9f), y(4f))
                }
                drawPath(arrow, tint, style = stroke)
                val body = Path().apply {
                    moveTo(x(4f), y(9f))
                    lineTo(x(14.5f), y(9f))
                    cubicTo(x(21.5f), y(9f), x(21.5f), y(20f), x(14.5f), y(20f))
                    lineTo(x(11f), y(20f))
                }
                drawPath(body, tint, style = stroke)
            }
            SrsIcon.VOLUME -> {
                val spk = Path().apply {
                    moveTo(x(11f), y(5f))
                    lineTo(x(6f), y(9f))
                    lineTo(x(2f), y(9f))
                    lineTo(x(2f), y(15f))
                    lineTo(x(6f), y(15f))
                    lineTo(x(11f), y(19f))
                    close()
                }
                drawPath(spk, tint, style = stroke)
                drawArc(
                    tint, -45f, 90f, false,
                    Offset(x(11.5f), y(7.5f)), Size(x(7f), y(9f)),
                    style = stroke
                )
                drawArc(
                    tint, -48f, 96f, false,
                    Offset(x(13f), y(4.5f)), Size(x(9.5f), y(15f)),
                    style = stroke
                )
            }
            SrsIcon.IMPORT -> {
                // 文件 + 向上箭头 ↑ (上传/导入)
                drawFileOutline(tint, stroke, ::x, ::y)
                drawLine(tint, pt(12f, 18.5f), pt(12f, 11.5f), sw, StrokeCap.Round)
                val up = Path().apply {
                    moveTo(x(9f), y(14.5f))
                    lineTo(x(12f), y(11.5f))
                    lineTo(x(15f), y(14.5f))
                }
                drawPath(up, tint, style = stroke)
            }
            SrsIcon.EXPORT -> {
                // 文件 + 向下箭头 ↓ (下载/导出)
                drawFileOutline(tint, stroke, ::x, ::y)
                drawLine(tint, pt(12f, 11.5f), pt(12f, 18.5f), sw, StrokeCap.Round)
                val dn = Path().apply {
                    moveTo(x(9f), y(15.5f))
                    lineTo(x(12f), y(18.5f))
                    lineTo(x(15f), y(15.5f))
                }
                drawPath(dn, tint, style = stroke)
            }
            SrsIcon.CSV -> {
                drawRoundRect(
                    tint,
                    Offset(x(3f), y(3f)),
                    Size(x(18f), y(18f)),
                    CornerRadius(x(2f), y(2f)),
                    style = stroke
                )
                drawLine(tint, pt(3f, 9f), pt(21f, 9f), sw)
                drawLine(tint, pt(3f, 15f), pt(21f, 15f), sw)
                drawLine(tint, pt(9f, 3f), pt(9f, 21f), sw)
                drawLine(tint, pt(15f, 3f), pt(15f, 21f), sw)
            }
            SrsIcon.INFO -> {
                drawCircle(tint, radius = x(9.5f), center = pt(12f, 12f), style = stroke)
                drawLine(tint, pt(12f, 16f), pt(12f, 11.5f), sw, StrokeCap.Round)
                drawCircle(tint, radius = sw * 0.65f, center = pt(12f, 8f))
            }
            SrsIcon.LAYERS -> {
                val p1 = Path().apply {
                    moveTo(x(12f), y(2.5f))
                    lineTo(x(2.5f), y(7.5f))
                    lineTo(x(12f), y(12.5f))
                    lineTo(x(21.5f), y(7.5f))
                    close()
                }
                val p2 = Path().apply {
                    moveTo(x(2.5f), y(12.5f))
                    lineTo(x(12f), y(17.5f))
                    lineTo(x(21.5f), y(12.5f))
                }
                val p3 = Path().apply {
                    moveTo(x(2.5f), y(17f))
                    lineTo(x(12f), y(21.5f))
                    lineTo(x(21.5f), y(17f))
                }
                drawPath(p1, tint, style = stroke)
                drawPath(p2, tint, style = stroke)
                drawPath(p3, tint, style = stroke)
            }
            SrsIcon.FOLDER -> {
                val p = Path().apply {
                    moveTo(x(3f), y(6f))
                    lineTo(x(10f), y(6f))
                    lineTo(x(12f), y(8.5f))
                    lineTo(x(21f), y(8.5f))
                    lineTo(x(21f), y(19f))
                    lineTo(x(3f), y(19f))
                    close()
                }
                drawPath(p, tint, style = stroke)
            }
            SrsIcon.SHAPES -> {
                val tri = Path().apply {
                    moveTo(x(12f), y(3f))
                    lineTo(x(6f), y(11f))
                    lineTo(x(18f), y(11f))
                    close()
                }
                drawPath(tri, tint, style = stroke)
                drawCircle(tint, radius = x(3f), center = pt(7.5f, 17.5f), style = stroke)
                drawRect(tint, Offset(x(14f), y(14.5f)), Size(x(6f), y(6f)), style = stroke)
            }
            SrsIcon.CHEVRON_DOWN -> {
                val p = Path().apply {
                    moveTo(x(6f), y(9f))
                    lineTo(x(12f), y(15f))
                    lineTo(x(18f), y(9f))
                }
                drawPath(p, tint, style = stroke)
            }
            SrsIcon.CHEVRON_UP -> {
                val p = Path().apply {
                    moveTo(x(6f), y(15f))
                    lineTo(x(12f), y(9f))
                    lineTo(x(18f), y(15f))
                }
                drawPath(p, tint, style = stroke)
            }
            SrsIcon.BULB -> {
                drawArc(
                    tint, 135f, 270f, false,
                    Offset(x(5.5f), y(2.5f)), Size(x(13f), y(13f)),
                    style = stroke
                )
                drawLine(tint, pt(9f, 18f), pt(15f, 18f), sw, StrokeCap.Round)
                drawLine(tint, pt(10f, 21f), pt(14f, 21f), sw, StrokeCap.Round)
                drawLine(tint, pt(8.5f, 14f), pt(9.5f, 16f), sw, StrokeCap.Round)
                drawLine(tint, pt(15.5f, 14f), pt(14.5f, 16f), sw, StrokeCap.Round)
            }
            SrsIcon.EYE -> {
                val p = Path().apply {
                    moveTo(x(2f), y(12f))
                    cubicTo(x(5.5f), y(5.5f), x(18.5f), y(5.5f), x(22f), y(12f))
                    cubicTo(x(18.5f), y(18.5f), x(5.5f), y(18.5f), x(2f), y(12f))
                    close()
                }
                drawPath(p, tint, style = stroke)
                drawCircle(tint, radius = x(3f), center = pt(12f, 12f), style = stroke)
            }
            SrsIcon.REDO -> {
                drawArc(
                    tint, 180f, 290f, false,
                    Offset(x(3f), y(3f)), Size(x(18f), y(18f)),
                    style = stroke
                )
                val arrow = Path().apply {
                    moveTo(x(3f), y(3f))
                    lineTo(x(3f), y(8.5f))
                    lineTo(x(8.5f), y(8.5f))
                }
                drawPath(arrow, tint, style = stroke)
            }
            SrsIcon.TRASH -> {
                drawLine(tint, pt(3f, 6f), pt(21f, 6f), sw, StrokeCap.Round)
                val bin = Path().apply {
                    moveTo(x(5f), y(6f))
                    lineTo(x(6.5f), y(20f))
                    lineTo(x(17.5f), y(20f))
                    lineTo(x(19f), y(6f))
                }
                drawPath(bin, tint, style = stroke)
                drawLine(tint, pt(10f, 10.5f), pt(10f, 16.5f), sw, StrokeCap.Round)
                drawLine(tint, pt(14f, 10.5f), pt(14f, 16.5f), sw, StrokeCap.Round)
                val top = Path().apply {
                    moveTo(x(9f), y(6f))
                    lineTo(x(9f), y(3.5f))
                    lineTo(x(15f), y(3.5f))
                    lineTo(x(15f), y(6f))
                }
                drawPath(top, tint, style = stroke)
            }
            SrsIcon.PLAY -> {
                val p = Path().apply {
                    moveTo(x(6f), y(4f))
                    lineTo(x(20f), y(12f))
                    lineTo(x(6f), y(20f))
                    close()
                }
                drawPath(p, tint)
            }
            SrsIcon.SETTINGS -> {
                drawCircle(tint, radius = x(3.5f), center = pt(12f, 12f), style = stroke)
                drawCircle(tint, radius = x(8f), center = pt(12f, 12f), style = stroke)
            }
        }
    }
}

private fun DrawScope.drawFileOutline(
    tint: Color,
    stroke: Stroke,
    x: (Float) -> Float,
    y: (Float) -> Float
) {
    val file = Path().apply {
        moveTo(x(14f), y(2.5f))
        lineTo(x(6f), y(2.5f))
        lineTo(x(4.5f), y(4f))
        lineTo(x(4.5f), y(20f))
        lineTo(x(6f), y(21.5f))
        lineTo(x(18f), y(21.5f))
        lineTo(x(19.5f), y(20f))
        lineTo(x(19.5f), y(8f))
        close()
    }
    drawPath(file, tint, style = stroke)
    val fold = Path().apply {
        moveTo(x(14f), y(2.5f))
        lineTo(x(14f), y(8f))
        lineTo(x(19.5f), y(8f))
    }
    drawPath(fold, tint, style = stroke)
}

// ===== 自适应单行标题(确保不同屏幕与大字体下不裁切、不省略) =====
@Composable
private fun AutoResizeSingleLineText(
    text: String,
    color: Color,
    fontFamily: FontFamily,
    fontWeight: FontWeight,
    maxFontSize: TextUnit = 17.sp,
    minFontSize: TextUnit = 11.sp,
    modifier: Modifier = Modifier
) {
    var fontSize by remember(text) { mutableStateOf(maxFontSize) }
    Text(
        text = text,
        color = color,
        fontFamily = fontFamily,
        fontWeight = fontWeight,
        fontSize = fontSize,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        onTextLayout = { result ->
            if (result.didOverflowWidth && fontSize > minFontSize) {
                val next = (fontSize.value - 0.7f).coerceAtLeast(minFontSize.value)
                fontSize = next.sp
            }
        },
        modifier = modifier
    )
}

// ===== 主应用 Composable =====
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SakubunSrsLesson6App() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val defaultDeck = remember { buildDefaultDeckLesson6() }
    val initialMeta = remember { SrsStorage.loadMeta(context) }

    var deck by remember {
        mutableStateOf(
            if (initialMeta.isCustomDeck) assignCardKeys(initialMeta.customRows) else defaultDeck
        )
    }
    var deckLabel by remember {
        mutableStateOf(if (initialMeta.isCustomDeck) initialMeta.customLabel else LESSON_FULL)
    }
    var isCustomDeck by remember { mutableStateOf(initialMeta.isCustomDeck) }

    val schedMap = remember {
        mutableStateMapOf<String, CardSched>().apply {
            putAll(SrsStorage.loadSched(context, deckFingerprint(deck)))
        }
    }

    var fCat by remember { mutableStateOf(initialMeta.fCat) }
    var fTyp by remember { mutableStateOf(initialMeta.fTyp) }
    var filtersExpanded by remember { mutableStateOf(false) }

    var cramMode by remember { mutableStateOf(false) }
    var cramQueue by remember { mutableStateOf<List<SrsCard>>(emptyList()) }
    var finishedCram by remember { mutableStateOf(false) }

    var curCard by remember { mutableStateOf<SrsCard?>(null) }
    var shown by remember { mutableStateOf(false) }
    var showHint by remember { mutableStateOf(false) }
    var session by remember { mutableStateOf(SessionStat()) }
    val undoStack = remember { mutableStateListOf<UndoSnapshot>() }
    var quoteText by remember { mutableStateOf(QUOTES.first()) }
    var tickCounter by remember { mutableIntStateOf(0) }

    // 弹窗状态
    var showHelpModal by remember { mutableStateOf(false) }
    var showTtsModal by remember { mutableStateOf(false) }
    var activeDialog by remember { mutableStateOf<DialogConfig?>(null) }

    // TTS 状态
    var ttsSettings by remember { mutableStateOf(initialMeta.tts) }
    var ttsInstance by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }
    var ttsStatusMsg by remember { mutableStateOf("音声エンジンを初期化しています...") }
    var ttsEngines by remember { mutableStateOf<List<TtsEngineOption>>(emptyList()) }
    var ttsVoices by remember { mutableStateOf<List<String>>(emptyList()) }
    var activeSpeakSlot by remember { mutableStateOf<String?>(null) }
    var ttsReloadNonce by remember { mutableIntStateOf(0) }

    fun toast(msg: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    fun persistMeta() {
        SrsStorage.saveMeta(context, ttsSettings, fCat, fTyp, isCustomDeck, deckLabel, deck)
    }

    fun persistSched() {
        SrsStorage.saveSched(context, deckFingerprint(deck), schedMap)
    }

    fun stateOf(card: SrsCard): CardSched = schedMap[card.key] ?: CardSched()

    fun stopSpeech() {
        try {
            ttsInstance?.stop()
        } catch (_: Exception) {
        }
        activeSpeakSlot = null
    }

    fun speakText(text: String, slot: String?) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val engine = ttsInstance
        if (engine == null || !ttsReady) {
            toast("読み上げエンジンが準備できていません。スピーカー設定をご確認ください。")
            return
        }
        try {
            engine.stop()
            engine.setSpeechRate(ttsSettings.rate)
            val chosenVoice = ttsSettings.voiceName
            if (chosenVoice.isNotEmpty()) {
                val found = try {
                    engine.voices?.firstOrNull { it.name == chosenVoice }
                } catch (_: Exception) {
                    null
                }
                if (found != null) {
                    engine.voice = found
                } else {
                    engine.language = Locale.JAPANESE
                }
            } else {
                engine.language = Locale.JAPANESE
            }
            activeSpeakSlot = slot
            engine.speak(clean, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
        } catch (_: Exception) {
            activeSpeakSlot = null
            toast("音声読み上げに失敗しました。端末 TTS 設定をご確認ください。")
        }
    }

    // 初始化 / 切换 TTS 引擎 (自动检测日语引擎)
    DisposableEffect(ttsSettings.enginePkg, ttsReloadNonce) {
        ttsReady = false
        ttsStatusMsg = "音声エンジンを初期化しています..."
        var created: TextToSpeech? = null
        val listener = TextToSpeech.OnInitListener { status ->
            val engine = created
            if (status == TextToSpeech.SUCCESS && engine != null) {
                val engineList = try {
                    engine.engines.map { TtsEngineOption(it.name, it.label) }
                } catch (_: Exception) {
                    emptyList()
                }
                ttsEngines = engineList

                // 若尚未指定引擎，且当前默认引擎不支持日语，自动切换到 Google TTS
                val jpAvail = try {
                    engine.isLanguageAvailable(Locale.JAPANESE)
                } catch (_: Exception) {
                    TextToSpeech.LANG_MISSING_DATA
                }
                if (ttsSettings.enginePkg.isEmpty() && jpAvail < TextToSpeech.LANG_AVAILABLE) {
                    val google = engineList.firstOrNull { it.packageName == "com.google.android.tts" }
                    if (google != null) {
                        ttsSettings = ttsSettings.copy(enginePkg = google.packageName)
                        persistMeta()
                        return@OnInitListener
                    }
                }

                try {
                    engine.language = Locale.JAPANESE
                } catch (_: Exception) {
                }

                val allVoices = try {
                    engine.voices?.toList().orEmpty()
                } catch (_: Exception) {
                    emptyList()
                }
                val jaVoices = allVoices
                    .filter { it.locale.language.equals("ja", ignoreCase = true) }
                    .sortedBy { it.name }

                val voiceNames = if (jaVoices.isNotEmpty()) {
                    jaVoices.map { it.name }
                } else {
                    allVoices.take(20).map { it.name }
                }
                ttsVoices = voiceNames

                if (jaVoices.isNotEmpty()) {
                    val currentValid = jaVoices.any { it.name == ttsSettings.voiceName }
                    if (!currentValid) {
                        val pref = jaVoices.firstOrNull { !it.isNetworkConnectionRequired } ?: jaVoices.first()
                        ttsSettings = ttsSettings.copy(voiceName = pref.name)
                        persistMeta()
                    }
                    ttsStatusMsg = "日本語音声 ${jaVoices.size} 件を検出しました。"
                } else if (jpAvail >= TextToSpeech.LANG_AVAILABLE) {
                    ttsStatusMsg = "日本語読み上げに対応しています(既定音声)。"
                } else {
                    ttsStatusMsg = "日本語音声が見つかりません。下の「音声エンジン」切替または「端末 TTS 設定」から日本語音声を追加してください。"
                }

                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        scope.launch { activeSpeakSlot = null }
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        scope.launch { activeSpeakSlot = null }
                    }
                    override fun onError(utteranceId: String?, errorCode: Int) {
                        scope.launch { activeSpeakSlot = null }
                    }
                })
                ttsReady = true
            } else {
                ttsReady = false
                ttsStatusMsg = "音声エンジンの初期化に失敗しました。端末 TTS 設定を確認してください。"
            }
        }

        created = if (ttsSettings.enginePkg.isNotBlank()) {
            TextToSpeech(context.applicationContext, listener, ttsSettings.enginePkg)
        } else {
            TextToSpeech(context.applicationContext, listener)
        }
        ttsInstance = created

        onDispose {
            try {
                created?.stop()
                created?.shutdown()
            } catch (_: Exception) {
            }
            if (ttsInstance === created) {
                ttsInstance = null
            }
            ttsReady = false
            activeSpeakSlot = null
        }
    }

    // 筛选分类与类型列表
    val categories = remember(deck) { deck.map { it.category.ifBlank { "未分類" } }.distinct() }
    val types = remember(deck) { deck.map { it.type.ifBlank { "カード" } }.distinct() }

    LaunchedEffect(categories, types) {
        if (fCat != "all" && !categories.contains(fCat)) fCat = "all"
        if (fTyp != "all" && !types.contains(fTyp)) fTyp = "all"
    }

    fun filteredDeck(): List<SrsCard> {
        return deck.filter { c ->
            val cat = c.category.ifBlank { "未分類" }
            val typ = c.type.ifBlank { "カード" }
            (fCat == "all" || cat == fCat) && (fTyp == "all" || typ == fTyp)
        }
    }

    fun buildNormalQueue(nowMs: Long = System.currentTimeMillis()): List<SrsCard> {
        val list = filteredDeck()
        val lrnDue = ArrayList<SrsCard>()
        val lrnSoon = ArrayList<SrsCard>()
        val revDue = ArrayList<SrsCard>()
        val nw = ArrayList<SrsCard>()
        for (c in list) {
            val s = stateOf(c)
            when (s.st) {
                "new" -> nw.add(c)
                "lrn", "relrn" -> {
                    if (s.due <= nowMs) lrnDue.add(c)
                    else if (s.due <= nowMs + LEARN_AHEAD_MS) lrnSoon.add(c)
                }
                else -> {
                    if (s.due <= nowMs) revDue.add(c)
                }
            }
        }
        lrnDue.sortBy { stateOf(it).due }
        lrnSoon.sortBy { stateOf(it).due }
        revDue.sortBy { stateOf(it).due }
        val q = ArrayList<SrsCard>(lrnDue.size + revDue.size + nw.size)
        q.addAll(lrnDue)
        q.addAll(revDue)
        q.addAll(nw)
        return if (q.isNotEmpty()) q else lrnSoon
    }

    fun advanceNext() {
        if (cramMode) {
            if (cramQueue.isEmpty()) {
                cramMode = false
                finishedCram = true
                curCard = null
                shown = false
                showHint = false
                quoteText = QUOTES.random()
            } else {
                finishedCram = false
                curCard = cramQueue.first()
                shown = false
                showHint = false
                if (ttsSettings.autoSpeak) speakText(curCard!!.front, "front")
            }
            return
        }
        val q = buildNormalQueue()
        if (q.isEmpty()) {
            finishedCram = false
            curCard = null
            shown = false
            showHint = false
            quoteText = QUOTES.random()
        } else {
            finishedCram = false
            curCard = q.first()
            shown = false
            showHint = false
            if (ttsSettings.autoSpeak) speakText(curCard!!.front, "front")
        }
    }

    // 启动时加载首张卡
    LaunchedEffect(Unit) {
        advanceNext()
    }

    // 完成页自动到期刷新定时器(2小时内有待复习卡自动唤醒)
    LaunchedEffect(curCard, tickCounter, fCat, fTyp, cramMode, deck) {
        if (curCard == null && !cramMode) {
            val nowMs = System.currentTimeMillis()
            val list = filteredDeck()
            val nextDue = list
                .map { stateOf(it) }
                .filter { it.st != "new" && it.due > nowMs }
                .minOfOrNull { it.due }
            if (nextDue != null) {
                val wait = nextDue - nowMs
                if (wait in 1..(2L * 60L * MIN_MS)) {
                    delay(wait + 500L)
                    tickCounter++
                    advanceNext()
                }
            }
        }
    }

    fun applyRefilter(newCat: String, newTyp: String) {
        stopSpeech()
        fCat = newCat
        fTyp = newTyp
        cramMode = false
        cramQueue = emptyList()
        undoStack.clear()
        session = SessionStat()
        persistMeta()
        advanceNext()
    }

    fun adoptDeck(rows: List<SrsCard>, label: String, custom: Boolean) {
        stopSpeech()
        val assigned = assignCardKeys(rows)
        deck = assigned
        deckLabel = label.replace(Regex("\\.(csv|txt)$", RegexOption.IGNORE_CASE), "").ifBlank { LESSON_FULL }
        isCustomDeck = custom
        fCat = "all"
        fTyp = "all"
        cramMode = false
        cramQueue = emptyList()
        undoStack.clear()
        session = SessionStat()
        schedMap.clear()
        schedMap.putAll(SrsStorage.loadSched(context, deckFingerprint(assigned)))
        persistMeta()
        advanceNext()
    }

    fun revealCard() {
        val c = curCard ?: return
        if (shown) return
        shown = true
        if (ttsSettings.autoSpeak) speakText(c.back, "back")
    }

    fun gradeCard(g: String) {
        val c = curCard ?: return
        if (!shown) return
        stopSpeech()

        val prevState = stateOf(c)
        undoStack.add(
            UndoSnapshot(
                cramMode = cramMode,
                card = c,
                key = c.key,
                prevState = prevState,
                prevSession = session,
                prevCramQueue = if (cramMode) cramQueue.toList() else null
            )
        )
        if (undoStack.size > 30) undoStack.removeAt(0)

        val nextSession = when (g) {
            "again" -> session.copy(again = session.again + 1, reviewed = session.reviewed + 1)
            "hard" -> session.copy(hard = session.hard + 1, reviewed = session.reviewed + 1)
            "good" -> session.copy(good = session.good + 1, reviewed = session.reviewed + 1)
            else -> session.copy(easy = session.easy + 1, reviewed = session.reviewed + 1)
        }
        session = nextSession

        if (cramMode) {
            val mutable = cramQueue.toMutableList()
            if (mutable.isNotEmpty()) {
                val item = mutable.removeAt(0)
                if (g == "again") mutable.add(item)
            }
            cramQueue = mutable
            advanceNext()
            return
        }

        schedMap[c.key] = applyGrade(prevState, g)
        persistSched()
        advanceNext()
    }

    fun undoLast() {
        if (undoStack.isEmpty()) return
        stopSpeech()
        val snap = undoStack.removeAt(undoStack.lastIndex)
        cramMode = snap.cramMode
        schedMap[snap.key] = snap.prevState
        session = snap.prevSession
        if (snap.cramMode && snap.prevCramQueue != null) {
            cramQueue = snap.prevCramQueue
        }
        curCard = snap.card
        shown = false
        showHint = false
        persistSched()
    }

    fun confirmResetProgress() {
        activeDialog = DialogConfig(
            title = "学習履歴の消去",
            message = "現在のデッキの学習履歴(間隔・到期日)をすべて消去します。よろしいですか。",
            confirmMode = true,
            danger = true,
            okLabel = "消去する",
            onConfirm = {
                stopSpeech()
                schedMap.clear()
                cramMode = false
                cramQueue = emptyList()
                undoStack.clear()
                session = SessionStat()
                SrsStorage.clearSched(context, deckFingerprint(deck))
                advanceNext()
                toast("学習履歴を消去しました。")
            }
        )
    }

    // ===== 文件导入导出 Launchers =====
    fun readUriText(uri: Uri): String? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).readText()
            }
        } catch (_: Exception) {
            null
        }
    }

    fun queryDisplayName(uri: Uri): String {
        return try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        } catch (_: Exception) {
            null
        } ?: "取り込みデッキ"
    }

    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = readUriText(uri)
        if (text == null) {
            activeDialog = DialogConfig("読み込みエラー", "ファイルを読み込めませんでした。UTF-8 の CSV か確認してください。")
            return@rememberLauncherForActivityResult
        }
        val parsed = parseCsv(text)
        val missing = REQUIRED_CSV_COLS.filter { !parsed.fields.contains(it) }
        if (missing.isNotEmpty()) {
            activeDialog = DialogConfig(
                "CSV 読み込みエラー",
                "CSV のヘッダに不足している列があります: ${missing.joinToString(", ")}\n現在のデッキを維持します。"
            )
            return@rememberLauncherForActivityResult
        }
        val cards = parsed.rows.mapNotNull { r ->
            val front = r["表面"].orEmpty().trim()
            val back = r["裏面"].orEmpty().trim()
            if (front.isEmpty() || back.isEmpty()) null
            else SrsCard(
                item = r["項目"].orEmpty().ifBlank { front.take(24) },
                category = r["カテゴリ"].orEmpty().ifBlank { "未分類" },
                type = r["タイプ"].orEmpty().ifBlank { "カード" },
                front = front,
                back = back,
                hint = r["ヒント"].orEmpty(),
                example = r["例文"].orEmpty(),
                exampleZh = r["例文訳"].orEmpty(),
                tags = r["タグ"].orEmpty().ifBlank { "取り込み" }
            )
        }
        if (cards.isEmpty()) {
            activeDialog = DialogConfig("CSV 読み込みエラー", "有効な行がありません(表面・裏面は必須)。現在のデッキを維持します。")
            return@rememberLauncherForActivityResult
        }
        adoptDeck(cards, queryDisplayName(uri), custom = true)
        toast("CSV から ${cards.size} 枚を読み込みました。")
    }

    val ankiInLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = readUriText(uri)
        if (text == null) {
            activeDialog = DialogConfig("読み込みエラー", "ファイルを読み込めませんでした。")
            return@rememberLauncherForActivityResult
        }
        val res = parseAnkiTxt(text)
        if (res.cards.isEmpty()) {
            activeDialog = DialogConfig(
                "Anki 取り込みエラー",
                "取り込めるノートがありません。\nAnki の「書き出し」で『メモをテキスト形式で』を選び、タブ区切りの .txt ファイルを指定してください。"
            )
            return@rememberLauncherForActivityResult
        }
        val name = res.deckName.ifBlank { queryDisplayName(uri) }
        adoptDeck(res.cards, name, custom = true)
        toast("Anki 形式から ${res.cards.size} 枚を取り込みました。")
    }

    val ankiOutLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val content = buildAnkiExportText(deckLabel, deck)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(content.toByteArray(StandardCharsets.UTF_8))
            }
            toast("Anki 取込用ファイルを書き出しました。")
        } catch (_: Exception) {
            activeDialog = DialogConfig("書き出しエラー", "ファイルの保存に失敗しました。")
        }
    }

    // 实时队列计数
    val nowMs = System.currentTimeMillis()
    val fList = filteredDeck()
    var countNew = 0
    var countDue = 0
    var countDone = 0
    for (c in fList) {
        val s = stateOf(c)
        when {
            s.st == "new" -> countNew++
            s.st == "lrn" || s.st == "relrn" || s.due <= nowMs -> countDue++
            else -> countDone++
        }
    }
    val progressRatio = if (fList.isEmpty()) 0f else (countDone.toFloat() / fList.size.toFloat()).coerceIn(0f, 1f)
    val filterSummary = buildList {
        if (fCat != "all") add(fCat)
        if (fTyp != "all") add(fTyp)
    }.joinToString(" / ").ifEmpty { "すべて" }

    val displayTitle = if (isCustomDeck) "作文知識 SRS — $deckLabel" else APP_TITLE_SHORT

    Scaffold(
        containerColor = ColPaper,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // ===== 顶部导航栏 =====
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ColPanel)
            ) {
                // 第一行: 自适应单行标题
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AutoResizeSingleLineText(
                        text = displayTitle,
                        color = ColInk,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.ExtraBold,
                        maxFontSize = 16.5.sp,
                        minFontSize = 11.sp,
                        modifier = Modifier.weight(1f)
                    )
                }

                // 第二行: 6 个等宽功能按键(与第七课布局统一，绝不裁切)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TopIconButton(
                        icon = SrsIcon.UNDO,
                        borderColor = ColInk,
                        tint = ColInk,
                        enabled = undoStack.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                        onClick = { undoLast() }
                    )
                    TopIconButton(
                        icon = SrsIcon.VOLUME,
                        borderColor = ColInk,
                        tint = ColInk,
                        modifier = Modifier.weight(1f),
                        onClick = { showTtsModal = true }
                    )
                    TopIconButton(
                        icon = SrsIcon.IMPORT,
                        borderColor = ColMurasaki,
                        tint = ColMurasaki,
                        modifier = Modifier.weight(1f),
                        onClick = { ankiInLauncher.launch(arrayOf("text/plain", "*/*")) }
                    )
                    TopIconButton(
                        icon = SrsIcon.EXPORT,
                        borderColor = ColInk,
                        tint = ColInk,
                        modifier = Modifier.weight(1f),
                        onClick = { ankiOutLauncher.launch("anki_import_lesson6.txt") }
                    )
                    TopIconButton(
                        icon = SrsIcon.CSV,
                        borderColor = ColInk,
                        tint = ColInk,
                        modifier = Modifier.weight(1f),
                        onClick = { csvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "*/*")) }
                    )
                    TopIconButton(
                        icon = SrsIcon.INFO,
                        borderColor = ColAi,
                        tint = ColAi,
                        bgColor = ColAiSoft,
                        modifier = Modifier.weight(1f),
                        onClick = { showHelpModal = true }
                    )
                }

                // 第三行: 3 个计数徽章 + 可折叠絞り込み栏合并同行
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CountPill(SrsIcon.SEED, countNew, ColAi)
                    CountPill(SrsIcon.ROTATE, countDue, ColShu)
                    CountPill(SrsIcon.CHECK, countDone, ColMidori)
                    Spacer(Modifier.width(2.dp))
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(ColWhite)
                            .border(1.5.dp, if (fCat != "all" || fTyp != "all") ColAi else ColLine, RoundedCornerShape(10.dp))
                            .clickable { filtersExpanded = !filtersExpanded }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            VectorIcon(SrsIcon.LAYERS, if (fCat != "all" || fTyp != "all") ColAi else ColSoft, Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "絞り込み: $filterSummary",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (fCat != "all" || fTyp != "all") ColAi else ColInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        VectorIcon(
                            if (filtersExpanded) SrsIcon.CHEVRON_UP else SrsIcon.CHEVRON_DOWN,
                            ColSoft,
                            Modifier.size(14.dp)
                        )
                    }
                }

                // 展开的二段筛选面板
                if (filtersExpanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FilterChipPill(
                                label = "すべて",
                                active = fCat == "all" && fTyp == "all",
                                isAll = true,
                                icon = SrsIcon.LAYERS,
                                onClick = { applyRefilter("all", "all") }
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            VectorIcon(SrsIcon.FOLDER, ColSoft, Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("カテゴリ", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = ColSoft)
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            categories.forEach { cat ->
                                FilterChipPill(
                                    label = cat,
                                    active = fCat == cat,
                                    onClick = { applyRefilter(if (fCat == cat) "all" else cat, fTyp) }
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            VectorIcon(SrsIcon.SHAPES, ColSoft, Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("タイプ", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = ColSoft)
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            types.forEach { typ ->
                                FilterChipPill(
                                    label = typ,
                                    active = fTyp == typ,
                                    onClick = { applyRefilter(fCat, if (fTyp == typ) "all" else typ) }
                                )
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                    }
                }

                // 进度条 + 底边框
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .background(ColWhite)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progressRatio)
                            .fillMaxHeight()
                            .background(ColMidori)
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(ColInk)
                )
            }

            // ===== 主舞台: 闪卡 或 完成页 =====
            val activeCard = curCard
            if (activeCard != null) {
                val cardState = stateOf(activeCard)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ColPanel,
                        border = BorderStroke(2.dp, ColInk),
                        shadowElevation = 3.dp,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            // 卡片顶部元信息栏
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(ColWhite)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                MetaTag(activeCard.category.ifBlank { "未分類" }, ColAi, ColWhite)
                                MetaTag(activeCard.type.ifBlank { "カード" }, ColSoft, ColWhite)
                                if (cramMode) {
                                    MetaTag(
                                        text = "自由復習(残${cramQueue.size}枚)",
                                        bg = ColMurasakiSoft,
                                        fg = ColMurasaki,
                                        border = ColMurasaki
                                    )
                                    Spacer(Modifier.weight(1f))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(ColWhite)
                                            .border(1.5.dp, ColMurasaki, RoundedCornerShape(10.dp))
                                            .clickable {
                                                stopSpeech()
                                                cramMode = false
                                                cramQueue = emptyList()
                                                undoStack.clear()
                                                advanceNext()
                                            }
                                            .padding(horizontal = 8.dp, vertical = 3.dp)
                                    ) {
                                        Text("終了", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ColMurasaki)
                                    }
                                } else {
                                    val stLabel = when (cardState.st) {
                                        "new" -> "新規"
                                        "lrn" -> "学習中"
                                        "relrn" -> "再学習中"
                                        else -> String.format(Locale.US, "復習 %d回 / %.2f", cardState.reps, cardState.ease)
                                    }
                                    MetaTag(stLabel, ColWhite, ColSoft, ColLine)
                                }
                            }
                            Box(Modifier.fillMaxWidth().height(2.dp).background(ColInk))

                            // 卡片内容滚动区
                            val scrollState = rememberScrollState()
                            LaunchedEffect(activeCard.key, shown) {
                                if (!shown) scrollState.scrollTo(0)
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .verticalScroll(scrollState)
                                    .padding(16.dp)
                            ) {
                                // 问题面 + 朗读按钮
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = activeCard.front,
                                        fontFamily = FontFamily.Serif,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 19.sp,
                                        lineHeight = 30.sp,
                                        color = ColInk,
                                        modifier = Modifier.weight(1f)
                                    )
                                    SpeakButton(
                                        active = activeSpeakSlot == "front",
                                        onClick = { speakText(activeCard.front, "front") }
                                    )
                                }

                                // ヒント
                                if (activeCard.hint.isNotBlank()) {
                                    Spacer(Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(ColWhite)
                                            .border(1.5.dp, ColLine, RoundedCornerShape(14.dp))
                                            .clickable { showHint = !showHint }
                                            .padding(horizontal = 11.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        VectorIcon(SrsIcon.BULB, ColSoft, Modifier.size(14.dp))
                                        Text("ヒント", fontSize = 12.sp, color = ColSoft, fontWeight = FontWeight.Medium)
                                    }
                                    if (showHint) {
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            text = activeCard.hint,
                                            fontSize = 13.5.sp,
                                            lineHeight = 20.sp,
                                            color = ColSoft
                                        )
                                    }
                                }

                                // 解答区(翻转后显示)
                                if (shown) {
                                    Spacer(Modifier.height(16.dp))
                                    Box(Modifier.fillMaxWidth().height(1.5.dp).background(ColLine))
                                    Spacer(Modifier.height(14.dp))

                                    // 背面解答框(左侧深蓝条等高撑满)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(IntrinsicSize.Min)
                                            .clip(RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp))
                                            .background(ColAiSoft)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(5.dp)
                                                .fillMaxHeight()
                                                .background(ColAi)
                                        )
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.Top,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = activeCard.back,
                                                fontSize = 15.5.sp,
                                                lineHeight = 26.sp,
                                                color = ColInk,
                                                modifier = Modifier.weight(1f)
                                            )
                                            SpeakButton(
                                                active = activeSpeakSlot == "back",
                                                onClick = { speakText(activeCard.back, "back") }
                                            )
                                        }
                                    }

                                    // 例文 + 例文訳 展示框
                                    if (activeCard.example.isNotBlank()) {
                                        Spacer(Modifier.height(12.dp))
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(IntrinsicSize.Min)
                                                .clip(RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp))
                                                .background(ColExBg)
                                                .border(
                                                    1.8.dp,
                                                    ColInk,
                                                    RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp)
                                                )
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(7.dp)
                                                    .fillMaxHeight()
                                                    .background(ColInk)
                                            )
                                            Row(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(horizontal = 11.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.Top,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = activeCard.example,
                                                        fontFamily = FontFamily.Serif,
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 15.sp,
                                                        lineHeight = 24.sp,
                                                        color = ColInk
                                                    )
                                                    if (activeCard.exampleZh.isNotBlank()) {
                                                        Spacer(Modifier.height(4.dp))
                                                        Text(
                                                            text = activeCard.exampleZh,
                                                            fontSize = 13.sp,
                                                            lineHeight = 20.sp,
                                                            color = ColSoft
                                                        )
                                                    }
                                                }
                                                SpeakButton(
                                                    active = activeSpeakSlot == "ex",
                                                    onClick = { speakText(activeCard.example, "ex") }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 卡片底部操作区
                            Box(Modifier.fillMaxWidth().height(2.dp).background(ColInk))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(ColPanel)
                                    .padding(horizontal = 10.dp, vertical = 10.dp)
                            ) {
                                if (!shown) {
                                    Button(
                                        onClick = { revealCard() },
                                        colors = ButtonDefaults.buttonColors(containerColor = ColInk, contentColor = ColPaper),
                                        shape = RoundedCornerShape(9.dp),
                                        border = BorderStroke(2.dp, ColInk),
                                        contentPadding = PaddingValues(vertical = 12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        VectorIcon(SrsIcon.EYE, ColPaper, Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("答えを見る", fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold)
                                    }
                                } else {
                                    val ivlPreview = if (cramMode) null else previewIntervals(cardState)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        RateButton(
                                            label = "Again",
                                            sub = if (cramMode) "末尾へ" else fmtIvl(ivlPreview!!.again),
                                            bg = ColShu,
                                            modifier = Modifier.weight(1f),
                                            onClick = { gradeCard("again") }
                                        )
                                        RateButton(
                                            label = "Hard",
                                            sub = if (cramMode) "記録なし" else fmtIvl(ivlPreview!!.hard),
                                            bg = ColDai,
                                            modifier = Modifier.weight(1f),
                                            onClick = { gradeCard("hard") }
                                        )
                                        RateButton(
                                            label = "Good",
                                            sub = if (cramMode) "記録なし" else fmtIvl(ivlPreview!!.good),
                                            bg = ColAi,
                                            modifier = Modifier.weight(1f),
                                            onClick = { gradeCard("good") }
                                        )
                                        RateButton(
                                            label = "Easy",
                                            sub = if (cramMode) "記録なし" else fmtIvl(ivlPreview!!.easy),
                                            bg = ColMidori,
                                            modifier = Modifier.weight(1f),
                                            onClick = { gradeCard("easy") }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // ===== 完成页 / 空筛选提示页 =====
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ColPanel,
                        border = BorderStroke(2.dp, ColInk),
                        shadowElevation = 3.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (fList.isEmpty()) {
                                Text(
                                    text = "該当するカードがありません",
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 20.sp,
                                    color = ColInk,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = "現在のカテゴリとタイプの組み合わせにはカードが含まれていません。別の条件を選ぶか、絞り込みを解除してください。",
                                    fontSize = 13.5.sp,
                                    color = ColSoft,
                                    textAlign = TextAlign.Center,
                                    lineHeight = 22.sp
                                )
                                Spacer(Modifier.height(18.dp))
                                ActionOutlineBtn(
                                    icon = SrsIcon.LAYERS,
                                    label = "絞り込みを解除",
                                    onClick = { applyRefilter("all", "all") }
                                )
                            } else {
                                val upcoming = fList
                                    .map { stateOf(it) }
                                    .filter { it.st != "new" && it.due > nowMs }
                                    .minOfOrNull { it.due }
                                val title = when {
                                    finishedCram -> "自由復習、一周完了!"
                                    session.reviewed > 0 -> "今日の学習、完了!"
                                    else -> "到期のカードはありません"
                                }
                                Text(
                                    text = title,
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 22.sp,
                                    color = ColInk,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = quoteText,
                                    fontSize = 13.5.sp,
                                    color = ColSoft,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(16.dp))
                                Text(
                                    text = buildString {
                                        append("今回の学習: ${session.reviewed} 枚\n")
                                        append("Again ${session.again} / Hard ${session.hard} / Good ${session.good} / Easy ${session.easy}\n")
                                        if (upcoming != null) {
                                            append("次回の復習: ${fmtIvl(upcoming - nowMs)}後")
                                        } else {
                                            append("すべて未学習です")
                                        }
                                    },
                                    fontSize = 14.sp,
                                    lineHeight = 25.sp,
                                    color = ColInk,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(18.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ActionOutlineBtn(
                                        icon = SrsIcon.REDO,
                                        label = "もう一周",
                                        onClick = {
                                            cramMode = true
                                            cramQueue = fList.toList()
                                            finishedCram = false
                                            undoStack.clear()
                                            session = SessionStat()
                                            advanceNext()
                                        }
                                    )
                                    if (fCat != "all" || fTyp != "all") {
                                        ActionOutlineBtn(
                                            icon = SrsIcon.LAYERS,
                                            label = "絞り込み解除",
                                            onClick = { applyRefilter("all", "all") }
                                        )
                                    }
                                    ActionOutlineBtn(
                                        icon = SrsIcon.TRASH,
                                        label = "学習履歴を消去",
                                        danger = true,
                                        onClick = { confirmResetProgress() }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // ===== 弹窗 1: 読み上げ設定 (多引擎选择 + 系统设置直达) =====
    if (showTtsModal) {
        TtsModalDialog(
            statusMsg = ttsStatusMsg,
            engines = ttsEngines,
            voices = ttsVoices,
            settings = ttsSettings,
            onUpdateSettings = { updated, needReinit ->
                ttsSettings = updated
                persistMeta()
                if (needReinit) ttsReloadNonce++
            },
            onTestSpeak = {
                speakText("エッセイは自分を表現する文章であると同時に、他者と心を通わせる文章でもある。", "test")
            },
            onOpenSystemTts = {
                try {
                    val intent = Intent("com.android.settings.TTS_SETTINGS").apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                } catch (_: Exception) {
                    try {
                        context.startActivity(Intent(Settings.ACTION_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        })
                    } catch (_: Exception) {
                        toast("端末の TTS 設定を開けませんでした。")
                    }
                }
            },
            onDismiss = { showTtsModal = false }
        )
    }

    // ===== 弹窗 2: 使い方・デッキ管理 =====
    if (showHelpModal) {
        HelpModalDialog(
            deckLabel = deckLabel,
            deckSize = deck.size,
            isCustomDeck = isCustomDeck,
            onRestoreDefault = {
                showHelpModal = false
                activeDialog = DialogConfig(
                    title = "既定デッキに戻す",
                    message = "内蔵の「第六課」既定デッキに戻しますか。(外部デッキの学習履歴は保持されます)",
                    confirmMode = true,
                    okLabel = "戻す",
                    onConfirm = {
                        adoptDeck(defaultDeck, LESSON_FULL, custom = false)
                        toast("内蔵の既定デッキに戻しました。")
                    }
                )
            },
            onResetProgress = {
                showHelpModal = false
                confirmResetProgress()
            },
            onDismiss = { showHelpModal = false }
        )
    }

    // ===== 弹窗 3: 确认 / 通知对话框 =====
    val dlg = activeDialog
    if (dlg != null) {
        SrsDialogBox(
            config = dlg,
            onDismiss = { activeDialog = null }
        )
    }
}

// ===== 通用组件 =====
@Composable
private fun TopIconButton(
    icon: SrsIcon,
    borderColor: Color,
    tint: Color,
    bgColor: Color = ColWhite,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val alpha = if (enabled) 1f else 0.36f
    Box(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor.copy(alpha = alpha))
            .border(1.8.dp, borderColor.copy(alpha = alpha), RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        VectorIcon(icon, tint.copy(alpha = alpha), Modifier.size(17.dp))
    }
}

@Composable
private fun CountPill(icon: SrsIcon, count: Int, color: Color) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(ColWhite)
            .border(1.5.dp, color, RoundedCornerShape(12.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        VectorIcon(icon, color, Modifier.size(12.dp))
        Text(
            text = count.toString(),
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            color = color
        )
    }
}

@Composable
private fun FilterChipPill(
    label: String,
    active: Boolean,
    isAll: Boolean = false,
    icon: SrsIcon? = null,
    onClick: () -> Unit
) {
    val bg = when {
        active && isAll -> ColInk
        active -> ColAiSoft
        else -> ColWhite
    }
    val fg = when {
        active && isAll -> ColWhite
        active -> ColAi
        else -> ColSoft
    }
    val border = when {
        active && isAll -> ColInk
        active -> ColAi
        else -> ColLine
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.5.dp, border, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (icon != null) {
            VectorIcon(icon, fg, Modifier.size(12.dp))
        }
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
            color = fg
        )
    }
}

@Composable
private fun MetaTag(
    text: String,
    bg: Color,
    fg: Color,
    border: Color? = null
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .then(
                if (border != null) Modifier.border(1.2.dp, border, RoundedCornerShape(10.dp))
                else Modifier
            )
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SpeakButton(active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) ColAi else ColWhite)
            .border(1.8.dp, ColInk, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        VectorIcon(SrsIcon.VOLUME, if (active) ColWhite else ColAi, Modifier.size(16.dp))
    }
}

@Composable
private fun RateButton(
    label: String,
    sub: String,
    bg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .border(2.dp, ColInk, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = ColWhite, maxLines = 1)
        Text(sub, fontSize = 10.5.sp, color = ColWhite.copy(alpha = 0.92f), maxLines = 1)
    }
}

@Composable
private fun ActionOutlineBtn(
    icon: SrsIcon,
    label: String,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    val col = if (danger) ColShu else ColInk
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(9.dp),
        border = BorderStroke(1.8.dp, col),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = ColWhite, contentColor = col),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
    ) {
        VectorIcon(icon, col, Modifier.size(15.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

// ===== 弹窗实现: 読み上げ設定 =====
@Composable
private fun TtsModalDialog(
    statusMsg: String,
    engines: List<TtsEngineOption>,
    voices: List<String>,
    settings: TtsSettings,
    onUpdateSettings: (TtsSettings, Boolean) -> Unit,
    onTestSpeak: () -> Unit,
    onOpenSystemTts: () -> Unit,
    onDismiss: () -> Unit
) {
    var engineMenuOpen by remember { mutableStateOf(false) }
    var voiceMenuOpen by remember { mutableStateOf(false) }
    var sliderRate by remember(settings.rate) { mutableFloatStateOf(settings.rate) }

    val selectedEngineLabel = remember(engines, settings.enginePkg) {
        if (settings.enginePkg.isBlank()) "端末の既定エンジン"
        else engines.firstOrNull { it.packageName == settings.enginePkg }?.label ?: settings.enginePkg
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = ColPanel,
            border = BorderStroke(2.dp, ColInk),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 600.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        VectorIcon(SrsIcon.VOLUME, ColInk, Modifier.size(19.dp))
                        Text("読み上げ設定", fontFamily = FontFamily.Serif, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = ColInk)
                    }
                    TextButton(onClick = onDismiss) {
                        Text("閉じる", color = ColInk, fontWeight = FontWeight.Bold)
                    }
                }

                Text(statusMsg, fontSize = 12.5.sp, color = ColSoft, lineHeight = 19.sp)
                Spacer(Modifier.height(12.dp))

                // 语音引擎选择
                Text("音声エンジン", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = ColInk)
                Spacer(Modifier.height(4.dp))
                Box(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(ColWhite)
                            .border(1.5.dp, ColLine, RoundedCornerShape(8.dp))
                            .clickable { engineMenuOpen = true }
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(selectedEngineLabel, fontSize = 13.sp, color = ColInk, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        VectorIcon(SrsIcon.CHEVRON_DOWN, ColSoft, Modifier.size(15.dp))
                    }
                    DropdownMenu(
                        expanded = engineMenuOpen,
                        onDismissRequest = { engineMenuOpen = false },
                        modifier = Modifier.background(ColWhite)
                    ) {
                        DropdownMenuItem(
                            text = { Text("端末の既定エンジン", fontSize = 13.sp) },
                            onClick = {
                                engineMenuOpen = false
                                onUpdateSettings(settings.copy(enginePkg = "", voiceName = ""), true)
                            }
                        )
                        engines.forEach { eng ->
                            DropdownMenuItem(
                                text = { Text("${eng.label} (${eng.packageName})", fontSize = 12.5.sp) },
                                onClick = {
                                    engineMenuOpen = false
                                    onUpdateSettings(settings.copy(enginePkg = eng.packageName, voiceName = ""), true)
                                }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // 音声选择
                Text("音声", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = ColInk)
                Spacer(Modifier.height(4.dp))
                Box(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(ColWhite)
                            .border(1.5.dp, ColLine, RoundedCornerShape(8.dp))
                            .clickable(enabled = voices.isNotEmpty()) { voiceMenuOpen = true }
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val vText = settings.voiceName.ifBlank {
                            if (voices.isEmpty()) "(利用可能な音声がありません)" else voices.first()
                        }
                        Text(vText, fontSize = 13.sp, color = ColInk, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        VectorIcon(SrsIcon.CHEVRON_DOWN, ColSoft, Modifier.size(15.dp))
                    }
                    DropdownMenu(
                        expanded = voiceMenuOpen,
                        onDismissRequest = { voiceMenuOpen = false },
                        modifier = Modifier.background(ColWhite)
                    ) {
                        voices.forEach { vName ->
                            DropdownMenuItem(
                                text = { Text(vName, fontSize = 12.5.sp) },
                                onClick = {
                                    voiceMenuOpen = false
                                    onUpdateSettings(settings.copy(voiceName = vName), false)
                                }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // 速度滑块
                Text(
                    text = String.format(Locale.US, "速度 %.2f", sliderRate),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = ColInk
                )
                Slider(
                    value = sliderRate,
                    onValueChange = { sliderRate = (it * 20f).roundToInt() / 20f },
                    onValueChangeFinished = {
                        onUpdateSettings(settings.copy(rate = sliderRate), false)
                    },
                    valueRange = 0.5f..1.5f,
                    colors = SliderDefaults.colors(thumbColor = ColAi, activeTrackColor = ColAi)
                )

                // 自动朗读开关
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onUpdateSettings(settings.copy(autoSpeak = !settings.autoSpeak), false) }
                ) {
                    Checkbox(
                        checked = settings.autoSpeak,
                        onCheckedChange = { onUpdateSettings(settings.copy(autoSpeak = it), false) },
                        colors = CheckboxDefaults.colors(checkedColor = ColAi)
                    )
                    Text("カード表示時に自動で読み上げる", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ColInk)
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ActionOutlineBtn(SrsIcon.PLAY, "テスト再生", onClick = onTestSpeak)
                    ActionOutlineBtn(SrsIcon.SETTINGS, "端末 TTS 設定", onClick = onOpenSystemTts)
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "日本語が読めない場合は「端末 TTS 設定」から Google 音声サービス等を選び、日本語(日本)の音声データをダウンロードしてください。",
                    fontSize = 11.5.sp,
                    color = ColSoft,
                    lineHeight = 18.sp
                )
            }
        }
    }
}

// ===== 弹窗实现: 使い方・デッキ管理 =====
@Composable
private fun HelpModalDialog(
    deckLabel: String,
    deckSize: Int,
    isCustomDeck: Boolean,
    onRestoreDefault: () -> Unit,
    onResetProgress: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = ColPanel,
            border = BorderStroke(2.dp, ColInk),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 620.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        VectorIcon(SrsIcon.INFO, ColAi, Modifier.size(19.dp))
                        Text("使い方・デッキ管理", fontFamily = FontFamily.Serif, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = ColInk)
                    }
                    TextButton(onClick = onDismiss) {
                        Text("閉じる", color = ColInk, fontWeight = FontWeight.Bold)
                    }
                }

                Text(
                    "答えを思い出してから「答えを見る」を押し、4つの自己評価(Again / Hard / Good / Easy)を選びます。復習間隔は午前4:00切替で自動計算されます。",
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = ColInk
                )
                Spacer(Modifier.height(10.dp))
                Text("上部ボタン一覧", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = ColInk)
                Spacer(Modifier.height(6.dp))

                IconLegendRow(SrsIcon.UNDO, ColInk, "直前の評価を取り消す(最大30手)")
                IconLegendRow(SrsIcon.VOLUME, ColInk, "日本語読み上げ設定(エンジン・速度)")
                IconLegendRow(SrsIcon.IMPORT, ColMurasaki, "Anki 形式(.txt)を取り込む (↑)")
                IconLegendRow(SrsIcon.EXPORT, ColInk, "Anki 取込用(.txt)を書き出す (↓)")
                IconLegendRow(SrsIcon.CSV, ColInk, "CSV(九列)をオフラインで読み込む")
                IconLegendRow(SrsIcon.INFO, ColAi, "使い方・デッキ管理を開く")

                Spacer(Modifier.height(10.dp))
                Text(
                    "完了画面の「もう一周」は進度を汚さない自由復習モードです(Again を押すと本ラウンド末尾へ戻ります)。",
                    fontSize = 12.5.sp,
                    lineHeight = 19.sp,
                    color = ColSoft
                )

                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(ColLine))
                Spacer(Modifier.height(10.dp))
                Text("デッキ管理", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = ColInk)
                Spacer(Modifier.height(4.dp))
                Text(
                    "現在: 「$deckLabel」 ($deckSize 枚 / ${if (isCustomDeck) "外部読み込み" else "内蔵既定デッキ"})",
                    fontSize = 12.5.sp,
                    color = ColSoft
                )
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isCustomDeck) {
                        ActionOutlineBtn(SrsIcon.REDO, "既定デッキに戻す", onClick = onRestoreDefault)
                    }
                    ActionOutlineBtn(SrsIcon.TRASH, "このデッキの履歴を消去", danger = true, onClick = onResetProgress)
                }
            }
        }
    }
}

@Composable
private fun IconLegendRow(icon: SrsIcon, tint: Color, desc: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(ColWhite)
                .border(1.4.dp, tint, RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center
        ) {
            VectorIcon(icon, tint, Modifier.size(14.dp))
        }
        Text(desc, fontSize = 12.5.sp, color = ColInk)
    }
}

// ===== 弹窗实现: 自定义确认 / 提示框 =====
@Composable
private fun SrsDialogBox(
    config: DialogConfig,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = ColPanel,
            border = BorderStroke(2.dp, ColInk),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = config.title,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp,
                    color = ColInk
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = config.message,
                    fontSize = 13.5.sp,
                    lineHeight = 21.sp,
                    color = ColInk
                )
                Spacer(Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (config.confirmMode) {
                        TextButton(onClick = onDismiss) {
                            Text("キャンセル", color = ColSoft, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    OutlinedButton(
                        onClick = {
                            val act = config.onConfirm
                            onDismiss()
                            act?.invoke()
                        },
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.8.dp, if (config.danger) ColShu else ColInk),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = ColWhite,
                            contentColor = if (config.danger) ColShu else ColInk
                        )
                    ) {
                        Text(config.okLabel, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
