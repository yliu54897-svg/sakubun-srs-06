package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.text.Html
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Calendar
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong

// ============================================================
// 作文知識 SRS — 第七課 描写文 原生 Android 版
// 零第三方依赖：仅使用 Android SDK + Jetpack Compose Material 3
// 功能与网页改订版完全一致：
//   - 内置 57 张应用编原子卡（含日语表述订正）
//   - 改良版 SM-2 调度（区分 lrn / relrn、凌晨 4:00 切日、20 分钟先取り学習）
//   - 自由复习模式（もう一周）、30 步撤销（Undo）、双层折叠筛选
//   - 原生 Android TextToSpeech 日语朗读（支持引擎切换、自动尝试 Google TTS、直达系统 TTS 设置）
//   - 原生 SAF 文件选择器：完全离线 CSV 导入 + Anki .txt 双向无损导入导出
//   - SharedPreferences 按卡组指纹隔离持久化，支持随时恢复默认卡组
// ============================================================

private object SrsColors {
    val Paper = Color(0xFFEEF0EA)
    val Panel = Color(0xFFFBFBF7)
    val Ink = Color(0xFF1E2328)
    val Soft = Color(0xFF616A72)
    val Ai = Color(0xFF25607F)
    val AiSoft = Color(0xFFE3EEF3)
    val Shu = Color(0xFFB03A2E)
    val Dai = Color(0xFFC8811F)
    val Midori = Color(0xFF3D7F5C)
    val Murasaki = Color(0xFF6A5A95)
    val MurasakiSoft = Color(0xFFEFEAF7)
    val Line = Color(0xFFD5D8CE)
    val ExampleBg = Color(0xFFF4EFE2)
    val White = Color(0xFFFFFFFF)
}

private const val DEFAULT_LESSON = "第七課 描写文"
private const val PREF_NAME = "jw_srs07_android_prefs"
private const val KEY_META = "jw_srs07_meta_v2"
private const val KEY_SCHED_PREFIX = "jw_srs07_sched_"

private const val MIN_MS = 60_000L
private const val DAY_MS = 24L * 60L * 60L * 1000L
private val LEARN_STEPS = longArrayOf(1L * MIN_MS, 10L * MIN_MS)
private const val LEARN_AHEAD_MS = 20L * MIN_MS

private val REQUIRED_CSV_COLUMNS = listOf(
    "項目", "カテゴリ", "タイプ", "表面", "裏面", "ヒント", "例文", "例文訳", "タグ"
)

private val QUOTES = listOf(
    "過ちて改めざる、これを過ちという。",
    "細部に神は宿る。",
    "継続は力なり。",
    "塵も積もれば山となる。",
    "千里の道も一歩から。",
    "初心忘るべからず。"
)

// ==================== 数据模型 ====================

data class FlashCard(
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

data class CardSchedule(
    val st: String = "new", // "new" | "lrn" | "relrn" | "rev"
    val step: Int = 0,
    val ease: Double = 2.5,
    val ivl: Int = 0,       // 天数
    val due: Long = 0L,     // 毫秒时间戳
    val reps: Int = 0,
    val lapses: Int = 0
)

enum class Grade { AGAIN, HARD, GOOD, EASY }

data class IntervalPreview(
    val again: Long,
    val hard: Long,
    val good: Long,
    val easy: Long
)

data class SessionStats(
    val again: Int = 0,
    val hard: Int = 0,
    val good: Int = 0,
    val easy: Int = 0,
    val reviewed: Int = 0
)

data class UndoSnapshot(
    val cramMode: Boolean,
    val card: FlashCard,
    val key: String,
    val prevState: CardSchedule,
    val prevSession: SessionStats,
    val prevCramQueue: List<FlashCard>?
)

data class TtsPrefs(
    val enginePkg: String = "",
    val voiceName: String = "",
    val rate: Float = 0.95f,
    val autoSpeak: Boolean = false
)

data class DialogRequest(
    val title: String,
    val message: String,
    val confirmMode: Boolean = false,
    val danger: Boolean = false,
    val okLabel: String = "OK",
    val onConfirm: (() -> Unit)? = null
)

// ==================== 内置第七课 57 张卡片 ====================

private fun buildDefaultDeck(): List<FlashCard> = assignCardKeys(
    listOf(
        FlashCard("描写文", "概念", "定義", "描写文とは、どのような文章か。", "視点である存在が主観的に物事の形や状態、心に感じたことを捉えて、言葉で記す文章。", "「主観的に捉えて記す」が核。", "", "", "第七課 概念 定義"),
        FlashCard("描写文", "概念", "逆引", "読み手の頭の中に鮮やかな絵を描くように、五感を使って情景を記す文章を何というか。", "描写文。", "説明文ではない。", "", "", "第七課 概念 逆引"),
        FlashCard("描写文の種類", "概念", "定義", "描写文は具体的にどのように分けられるか。", "人物描写、場面描写、景色描写などに分けられる。", "三つ挙げる。", "", "", "第七課 概念 定義"),
        FlashCard("描写文と説明文", "概念", "弁別", "描写文と説明文はどう違うか。", "説明文は事実を伝えることが目的だが、描写文の目的は単なる事実の伝達ではなく、読者にその場面や感情を生き生きと感じさせること。事実のリストでは、その場所の空気感や人々の暮らしぶりは伝わらない。", "導入で陳さんが陥った失敗。", "", "", "第七課 概念 弁別"),
        FlashCard("地図の説明になる原因", "概念", "弁別", "町にあるものを列挙しただけの作文が「地図の説明」のようになるのはなぜか。", "五感を使った描写がなく、擬音語・擬態語や人々の会話も入っていないため、雰囲気や活気が伝わらないから。さらに、その風景に対する自分の思いが加えられていないため、書き手ならではの描写にならない。", "五感・音・自分の心の三点が欠けている。", "", "", "第七課 概念 弁別"),
        FlashCard("描写文に求められる力", "概念", "定義", "日本語で描写文を書く際に求められるものは何か。", "細かい観察力と豊かな表現力。", "二つ答える。", "", "", "第七課 概念 定義"),
        FlashCard("五感を活用する", "技法", "技法", "描写文で五感を使うと、どのような効果があるか。", "視覚だけでなく聴覚・嗅覚・触覚・味覚を意識的に使うことで、文章に立体感を持たせ、読者が実際にその場にいるような感覚を与えることができる。", "立体感+臨場感。", "8月の夏祭りでは、ドンドンという太鼓の音と屋台の「いらっしゃい!」という声が町を包みます。", "", "第七課 技法 技法"),
        FlashCard("五感を活用する", "技法", "弁別", "「冷たい鼻を私の頬に押しつけながら」は、どの感覚を使った描写か。", "触覚。冷たさと圧力という肌の感覚で猫の存在を描いている。", "視覚以外の感覚に注目する。", "", "", "第七課 技法 弁別"),
        FlashCard("細かいところにこだわる", "技法", "技法", "「細かいところにこだわる」とは、どのように書くことか。", "観察力を養い、些細な部分を見逃さずに描写すること。朝日が昇る瞬間、風に揺れる木々の葉の音、小道を歩く人々の足音など、普段は意識しない出来事に焦点を当てると、情景が豊かに浮かび上がる。", "細かなディテールが文章に深みを与える。", "空は青く澄み、白い雲がゆっくりと流れています。", "", "第七課 技法 技法"),
        FlashCard("擬音語・擬態語", "技法", "技法", "描写で擬音語・擬態語を使うと、どのような効果があるか。", "情景に動きを与える。「散る」と書くだけでなく「ヒラヒラと花びらを散らし」とすることで、動きと質感が生まれ、文章が生き生きとする。", "動きを与えるのが役割。", "", "", "第七課 技法 技法"),
        FlashCard("比喩や擬人法", "技法", "技法", "比喩や擬人法を使うと、どのような効果があるか。", "より生き生きとした表現が可能になる。視覚的な美しさを描いたり、対象に生命感を与えたりできる。", "課文の例は「花の雪」「絵葉書のよう」「忍者みたい」。", "地面にはピンク色の花の雪が積もります。", "", "第七課 技法 技法"),
        FlashCard("時間の流れや情景の変化", "技法", "技法", "描写文で時間の流れを描くのはなぜ重要か。", "時間の流れを追いながら場面の変化を捉えることで、読者にリアリティを感じさせることができるから。", "「夏になると川辺でじゃぶじゃぶ」のような書き方。", "", "", "第七課 技法 技法"),
        FlashCard("五つのポイント", "技法", "順序", "描写文を書く際の五つのポイントを挙げよ。", "①五感を活用する ②細かいところにこだわる ③擬音語や擬態語を工夫する ④比喩や擬人法を使う ⑤時間の流れや情景の変化を描く。", "五つすべて。", "", "", "第七課 技法 順序"),
        FlashCard("自分の思いを加える", "技法", "技法", "描写の最後に自分の思いを加えるのはなぜか。", "その風景に対する自分の感情を言葉にすることで、誰にでも書ける説明ではない、自分だけの特別な描写になるから。", "「この町に生まれてよかった」の一文。", "", "", "第七課 技法 技法"),
        FlashCard("擬音語・擬態語", "語彙", "定義", "課文で「ヒラヒラ」はどのような様子・音を表しているか。", "花びらが軽く舞い落ちる様子", "例文中の用例を思い出す。", "", "", "第七課 語彙 定義"),
        FlashCard("擬音語・擬態語", "語彙", "定義", "課文で「ザクザク」はどのような様子・音を表しているか。", "畑の土を耕す音", "例文中の用例を思い出す。", "", "", "第七課 語彙 定義"),
        FlashCard("擬音語・擬態語", "語彙", "定義", "課文で「じゃぶじゃぶ」はどのような様子・音を表しているか。", "川辺で水遊びをする音", "例文中の用例を思い出す。", "", "", "第七課 語彙 定義"),
        FlashCard("擬音語・擬態語", "語彙", "定義", "課文で「きらきら」はどのような様子・音を表しているか。", "稲穂が光る様子", "例文中の用例を思い出す。", "", "", "第七課 語彙 定義"),
        FlashCard("擬音語・擬態語", "語彙", "定義", "課文で「ドンドン」はどのような様子・音を表しているか。", "太鼓の音", "例文中の用例を思い出す。", "", "", "第七課 語彙 定義"),
        FlashCard("擬音語・擬態語", "語彙", "定義", "課文で「ユサユサ」はどのような様子・音を表しているか。", "神輿が揺れながら進む様子", "例文中の用例を思い出す。", "", "", "第七課 語彙 定義"),
        FlashCard("擬音語・擬態語", "語彙", "定義", "課文で「ペタペタ」はどのような様子・音を表しているか。", "猫が布団の上を歩く音", "例文中の用例を思い出す。", "", "", "第七課 語彙 定義"),
        FlashCard("擬音語・擬態語", "語彙", "定義", "課文で「ゴロゴロ」はどのような様子・音を表しているか。", "猫がのどを鳴らす音", "例文中の用例を思い出す。", "", "", "第七課 語彙 定義"),
        FlashCard("擬音語・擬態語", "語彙", "定義", "課文で「ビュン」はどのような様子・音を表しているか。", "猫が突然跳び上がる様子", "例文中の用例を思い出す。", "", "", "第七課 語彙 定義"),
        FlashCard("擬音語・擬態語", "語彙", "定義", "課文で「ピクピク」はどのような様子・音を表しているか。", "耳がかすかに動く様子", "例文中の用例を思い出す。", "", "", "第七課 語彙 定義"),
        FlashCard("擬音語・擬態語", "語彙", "定義", "課文で「モコモコ」はどのような様子・音を表しているか。", "毛並みが厚くふくらむ様子", "例文中の用例を思い出す。", "", "", "第七課 語彙 定義"),
        FlashCard("擬音語・擬態語", "語彙", "定義", "課文で「シンシン」はどのような様子・音を表しているか。", "雪が静かに降り積もる様子", "例文中の用例を思い出す。", "", "", "第七課 語彙 定義"),
        FlashCard("擬音語・擬態語", "語彙", "定義", "課文で「プクプク」はどのような様子・音を表しているか。", "小さく息をしながら眠る様子", "例文中の用例を思い出す。", "", "", "第七課 語彙 定義"),
        FlashCard("擬態語の選択", "語彙", "産出", "「猫が眠る」を擬態語を使って描写せよ。", "参考: 温かいお腹の上でプクプクと眠る。", "課文の用例に倣う。", "", "", "第七課 語彙 産出"),
        FlashCard("擬態語の選択", "語彙", "産出", "「雪が降る」を擬態語を使って描写せよ。", "参考: 外で雪がシンシンと降り積もる音を聞きながら。", "静けさを表す語を選ぶ。", "", "", "第七課 語彙 産出"),
        FlashCard("例文(1)の構成", "例文", "順序", "例文「好きな季節」の四段落構成を述べよ。", "一段落目=季節の全体像(話題の提示・気候の推移・主観的感想)。二段落目=桜の情景(具体な体験例・五感描写・比喩表現)。三段落目=人間の新生活(具体な体験例・動作の並列描写)。四段落目=総括(結び・感情の強調・願望表現)。", "全体像→情景→人→総括。", "", "", "第七課 例文 順序"),
        FlashCard("推移型描写", "例文", "定義", "例文(1)の「推移型描写」とはどのような書き方か。", "「少しずつ」と「～ていき、～てきます」を用いて、気候の移り変わりを自然に伝える書き方。", "寒さが少しずつ引いていき、暖かい日が増えてきます。", "春になると、寒さが少しずつ引いていき、暖かい日が増えてきます。", "", "第七課 例文 定義"),
        FlashCard("花の雪", "例文", "定義", "例文(1)の「ピンク色の花の雪」はどのような表現技法か。", "桜吹雪を雪に例えた隠喩(暗喩・比喩)表現。視覚的な美しさを描写している。", "隠喩(暗喩)という語で答える。", "", "", "第七課 例文 定義"),
        FlashCard("冒頭の定型", "例文", "穴埋", "例文(1)の冒頭: 「私が一番好きな季節は春です。春が好きな理由は(　　　　)あります。」", "たくさん", "テーマ提示と後の段落展開の予告。", "", "", "第七課 例文 穴埋"),
        FlashCard("結びの型", "例文", "定義", "例文(1)の結びは、どのような役割を果たしているか。", "感情の強調や願望を描写する結び。「この素敵な季節が長く続いてほしいと思います」と願望で締めくくっている。", "感情の強調+願望。", "", "", "第七課 例文 定義"),
        FlashCard("例文(2)の構成", "例文", "順序", "例文「私の住んでいる町」の三段落構成を述べよ。", "一段落目=町の全体像(話題の提示・「～で(として)有名です」)。二段落目=各季節の美しさ(具体な体験例・五感描写・比喩表現・擬音語擬態語)。三段落目=総括(結び・感情の強調・願望表現)。", "全体像→四季→総括。", "", "", "第七課 例文 順序"),
        FlashCard("客観的事実の定型", "例文", "穴埋", "町の全体像を示す定型: 「私の街は、山と川に囲まれた自然豊かな町(　　　　)有名です。」", "として", "客観的事実を描写する定型表現。", "", "", "第七課 例文 穴埋"),
        FlashCard("赤い橋の描写", "例文", "定義", "「町のシンボルである赤い橋は、夕焼けに映えるとまるで絵葉書のようです」はどのような技法か。", "比喩表現。視覚的な美しさを描写している。", "「まるで～ようです」。", "", "", "第七課 例文 定義"),
        FlashCard("会話の挿入", "例文", "技法", "例文(2)で人々の会話を入れると、どのような効果があるか。", "文章が生き生きとし、町の活気や人々の温かい交流が伝わる。「おはよう!」「わあ、きれい!」「いらっしゃい!」「わっしょい!」といった声が場面に臨場感を与える。", "活気と温かさが伝わる。", "", "", "第七課 例文 技法"),
        FlashCard("農家の描写", "例文", "弁別", "「農家の人が畑を耕す」と、課文の描写はどう違うか。", "課文は「毎朝6時には、『おはよう!』と声をかけ合いながら、畑でザクザクと土を耕す音が響きます」と書き、時刻・会話・擬音語を加えている。これにより朝の清々しい空気や人々の温かい交流まで目に浮かぶ。", "時刻+会話+擬音語の三点追加。", "", "", "第七課 例文 弁別"),
        FlashCard("四季の描写", "例文", "順序", "例文(2)は四季をどの順に、どのような音と光で描いているか。", "春=桜がヒラヒラ散る。夏=川辺でじゃぶじゃぶ水遊びをする子どもの笑い声、8月の夏祭りのドンドンという太鼓と屋台の声、夜は浴衣姿の人々のわっしょいという掛け声と神輿のユサユサ。秋=田んぼの稲穂がきらきら光る風景。", "春夏秋の順に音が変わる。", "", "", "第七課 例文 順序"),
        FlashCard("例文(3)の技法", "例文", "定義", "例文「私のペット」で「まるで忍者みたいです」はどのような効果を持つか。", "比喩表現によって対象に生命感を付与する効果。", "生命感の付与。", "", "", "第七課 例文 定義"),
        FlashCard("例文(3)の時間", "例文", "順序", "例文(3)は、一日と季節の時間をどのように動かしているか。", "朝6時の朝日が部屋をオレンジ色に染める場面から始まり、昼の縁側での遊び、そして冬の夕暮れのストーブの前へと移る。時間の流れの変化を描いている。", "朝→昼→冬の夕暮れ。", "", "", "第七課 例文 順序"),
        FlashCard("例文(3)の五感", "例文", "弁別", "例文(3)で用いられている感覚を三つ指摘せよ。", "視覚(朝日がオレンジ色に染める、銀色の目、金色の光)、触覚(冷たい鼻を頬に押しつける)、聴覚(ゴロゴロという音、小石がコロコロ転がる音、雪がシンシン降る音)。", "視覚・触覚・聴覚。", "", "", "第七課 例文 弁別"),
        FlashCard("結びの願望", "例文", "穴埋", "例文(3)の結び: 「この幸せが(　　　　　　　)いいのに」と思います。", "ずっと続けば", "願望表現で締めくくる。", "", "", "第七課 例文 穴埋"),
        FlashCard("～うえで", "文型", "定義", "「～(V)うえで」の意味と用例を述べよ。", "何かをするにあたって、という意。例: 動物を飼ううえで気をつけることは人に迷惑をかけないことです。保健所に登録するうえで必要なものは鑑札です。", "動詞の辞書形に接続。", "", "", "第七課 文型 定義"),
        FlashCard("～たことがあります", "文型", "定義", "「～(V)たことがあります」の意味と用例を述べよ。", "経験を表す。例: 犬を飼ったことがあります。近所の人に迷惑をかけたことがあります。否定形は「ペットにかまれたことはありません」。", "動詞のタ形に接続。", "", "", "第七課 文型 定義"),
        FlashCard("使役形", "文型", "定義", "「～(V)(さ)せる」の用例を三つ挙げよ。", "毎朝公園を散歩させます。犬に芸を覚えさせました。予防接種をうけさせます。", "ペットの世話に使う使役。", "", "", "第七課 文型 定義"),
        FlashCard("使役形", "文型", "産出", "「犬・芸・覚える」を使役形で一文にせよ。", "犬に芸を覚えさせました。", "助詞は「に」。", "", "", "第七課 文型 産出"),
        FlashCard("関連語彙", "語彙", "定義", "ペットの世話に関する語を五つ挙げよ。", "えさ、ペットフード、首輪、しつけ、散歩、予防注射、動物病院、犬小屋、鳥かご、砂箱など。", "課文の関連言葉から。", "", "", "第七課 語彙 定義"),
        FlashCard("過ちて改めざる", "名句", "定義", "「過ちて改めざる、これを過ちという」の意味と出典は。", "過ちを犯しながら改めない、それこそが本当の過ちである、という意。出典は『論語』衛霊公第十五。", "過ち自体ではなく、改めないことが過ち。", "", "", "第七課 名句 定義"),
        FlashCard("五感への書き換え", "技法", "産出", "「町に公園がある」を、音と人の声を加えて描写文に書き換えよ。", "参考: 小さな公園では、家族連れが「わあ、きれい!」と声を上げながら写真を撮っている。", "事実の提示に、会話と動作を足す。", "", "", "第七課 技法 産出"),
        FlashCard("五感への書き換え", "技法", "産出", "「猫が近づいてくる」を、擬音語と触覚を使って描写せよ。", "参考: 「ニャー」と甘えた声で布団の上をペタペタ歩いてきて、冷たい鼻を私の頬に押しつけた。", "声+足音+触覚の三層。", "", "", "第七課 技法 産出"),
        FlashCard("比喩の産出", "技法", "産出", "「夕焼けに染まる橋」を比喩を使って描写せよ。", "参考: 夕焼けに映える赤い橋は、まるで絵葉書のようだった。", "「まるで～ようだ」の型。", "", "", "第七課 技法 産出"),
        FlashCard("冒頭の産出", "技法", "産出", "自分の町の全体像を「～として有名です」の型で一文書け。", "参考: 私の町は、古い石畳の路地が今も残る城下町として知られている。", "客観的事実から入る定型。", "", "", "第七課 技法 産出"),
        FlashCard("練習一", "課題", "産出", "練習一「私の住んでいる町」を書く際の観点を四つ挙げよ。", "①自分の町はどのような町か ②町はどんな様子か ③町会や祭りなどがあるか ④自分の町をどのように評価するか。", "様子・行事・評価。", "", "", "第七課 課題 産出"),
        FlashCard("課題作文", "課題", "産出", "課題二の要求を述べよ。", "描写文の書き方を理解して、関連言葉と文型を使い、描写文「私のペット」を400字ぐらい書くこと。", "関連語彙と文型の使用が条件。", "", "", "第七課 課題 産出"),
        FlashCard("課題作文", "課題", "産出", "400字の描写文「私のペット」を、どのような配分で書くか。", "参考: 一段落目80字(ペットの全体像と第一印象)→二・三段落目240字(朝・遊び・夜など時間を追った具体的場面。五感描写、擬音語擬態語、比喩を必ず入れる)→四段落目80字(結び。感情の強調または願望表現)。", "例文(3)の構成をなぞる。", "", "", "第七課 課題 産出")
    )
)

// ==================== 调度与工具函数 ====================

private fun assignCardKeys(rows: List<FlashCard>): List<FlashCard> {
    val seen = mutableMapOf<String, Int>()
    return rows.map { card ->
        val base = card.front.trim()
        val count = (seen[base] ?: 0) + 1
        seen[base] = count
        val uniqueKey = if (count == 1) base else "$base#$count"
        card.copy(key = uniqueKey)
    }
}

private fun deckFingerprint(deck: List<FlashCard>): String {
    val joined = deck.joinToString("|") { it.key.ifEmpty { it.front } }
    var h = 0
    for (ch in joined) {
        h = h * 31 + ch.code
    }
    return h.toString()
}

private fun studyDayStart(ts: Long): Long {
    val cal = Calendar.getInstance()
    cal.timeInMillis = ts
    cal.set(Calendar.HOUR_OF_DAY, 4)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    if (ts < cal.timeInMillis) {
        cal.add(Calendar.DAY_OF_YEAR, -1)
    }
    return cal.timeInMillis
}

private fun dueAfterDays(days: Int, nowMs: Long = System.currentTimeMillis()): Long {
    val cal = Calendar.getInstance()
    cal.timeInMillis = studyDayStart(nowMs)
    cal.add(Calendar.DAY_OF_YEAR, max(1, days))
    return cal.timeInMillis
}

private fun formatInterval(ms: Long): String {
    if (ms < 60L * MIN_MS) return "${max(1L, (ms.toDouble() / MIN_MS).roundToLong())}分"
    if (ms < DAY_MS) return "${(ms.toDouble() / (60L * MIN_MS)).roundToLong()}時間"
    val d = ms.toDouble() / DAY_MS
    if (d < 30.0) return "${d.roundToLong()}日"
    if (d < 365.0) return String.format(Locale.US, "%.1fか月", d / 30.0)
    return String.format(Locale.US, "%.1f年", d / 365.0)
}

private fun previewIntervals(s: CardSchedule): IntervalPreview {
    return when (s.st) {
        "rev" -> {
            val hardMs = max(DAY_MS, (s.ivl * 1.2).roundToLong() * DAY_MS)
            val goodMs = max(DAY_MS, (s.ivl * s.ease).roundToLong() * DAY_MS)
            val easyMs = max(goodMs + DAY_MS, (s.ivl * s.ease * 1.3).roundToLong() * DAY_MS)
            IntervalPreview(LEARN_STEPS[0], hardMs, goodMs, easyMs)
        }
        "relrn" -> {
            val gradDays = max(1, s.ivl)
            val hardMs = if (s.step == 0 && LEARN_STEPS.size > 1) {
                (LEARN_STEPS[0] + LEARN_STEPS[1]) / 2L
            } else {
                LEARN_STEPS[minOf(s.step, LEARN_STEPS.lastIndex)]
            }
            val goodMs = if (s.step + 1 < LEARN_STEPS.size) {
                LEARN_STEPS[s.step + 1]
            } else {
                gradDays * DAY_MS
            }
            val easyMs = max(gradDays + 1, 4) * DAY_MS
            IntervalPreview(LEARN_STEPS[0], hardMs, goodMs, easyMs)
        }
        else -> {
            val hardMs = if (s.step == 0 && LEARN_STEPS.size > 1) {
                (LEARN_STEPS[0] + LEARN_STEPS[1]) / 2L
            } else {
                LEARN_STEPS[minOf(s.step, LEARN_STEPS.lastIndex)]
            }
            val goodMs = if (s.step + 1 < LEARN_STEPS.size) {
                LEARN_STEPS[s.step + 1]
            } else {
                DAY_MS
            }
            IntervalPreview(LEARN_STEPS[0], hardMs, goodMs, 4L * DAY_MS)
        }
    }
}

private fun applyGrade(s: CardSchedule, g: Grade, nowMs: Long = System.currentTimeMillis()): CardSchedule {
    val p = previewIntervals(s)
    return when (s.st) {
        "rev" -> {
            when (g) {
                Grade.AGAIN -> s.copy(
                    lapses = s.lapses + 1,
                    ease = max(1.3, s.ease - 0.2),
                    st = "relrn",
                    step = 0,
                    ivl = max(1, (s.ivl * 0.5).roundToInt()),
                    due = nowMs + LEARN_STEPS[0]
                )
                Grade.HARD -> {
                    val days = max(1, (p.hard.toDouble() / DAY_MS).roundToInt())
                    s.copy(
                        ease = max(1.3, s.ease - 0.15),
                        ivl = days,
                        due = dueAfterDays(days, nowMs),
                        reps = s.reps + 1
                    )
                }
                Grade.GOOD -> {
                    val days = max(1, (p.good.toDouble() / DAY_MS).roundToInt())
                    s.copy(
                        ivl = days,
                        due = dueAfterDays(days, nowMs),
                        reps = s.reps + 1
                    )
                }
                Grade.EASY -> {
                    val days = max(1, (p.easy.toDouble() / DAY_MS).roundToInt())
                    s.copy(
                        ease = s.ease + 0.15,
                        ivl = days,
                        due = dueAfterDays(days, nowMs),
                        reps = s.reps + 1
                    )
                }
            }
        }
        "relrn" -> {
            when (g) {
                Grade.AGAIN -> s.copy(step = 0, due = nowMs + LEARN_STEPS[0])
                Grade.HARD -> s.copy(due = nowMs + p.hard)
                Grade.GOOD -> {
                    if (s.step + 1 < LEARN_STEPS.size) {
                        val nextStep = s.step + 1
                        s.copy(step = nextStep, due = nowMs + LEARN_STEPS[nextStep])
                    } else {
                        val days = max(1, s.ivl)
                        s.copy(st = "rev", ivl = days, due = dueAfterDays(days, nowMs), reps = s.reps + 1)
                    }
                }
                Grade.EASY -> {
                    val days = max(max(1, s.ivl) + 1, 4)
                    s.copy(st = "rev", ivl = days, due = dueAfterDays(days, nowMs), reps = s.reps + 1)
                }
            }
        }
        else -> {
            when (g) {
                Grade.AGAIN -> s.copy(st = "lrn", step = 0, due = nowMs + LEARN_STEPS[0])
                Grade.HARD -> s.copy(st = "lrn", due = nowMs + p.hard)
                Grade.GOOD -> {
                    if (s.step + 1 < LEARN_STEPS.size) {
                        val nextStep = s.step + 1
                        s.copy(st = "lrn", step = nextStep, due = nowMs + LEARN_STEPS[nextStep])
                    } else {
                        s.copy(st = "rev", ivl = 1, due = dueAfterDays(1, nowMs), reps = s.reps + 1)
                    }
                }
                Grade.EASY -> {
                    s.copy(st = "rev", ivl = 4, due = dueAfterDays(4, nowMs), reps = s.reps + 1)
                }
            }
        }
    }
}

// ==================== CSV / Anki 解析与导出 ====================

private data class CsvParseResult(val fields: List<String>, val data: List<Map<String, String>>)

private fun parseCsv(rawText: String): CsvParseResult {
    val s = rawText.removePrefix("\uFEFF")
    val rows = mutableListOf<List<String>>()
    val row = mutableListOf<String>()
    val field = StringBuilder()
    var inQuotes = false
    var i = 0
    while (i < s.length) {
        val ch = s[i]
        if (inQuotes) {
            if (ch == '"') {
                if (i + 1 < s.length && s[i + 1] == '"') {
                    field.append('"')
                    i++
                } else {
                    inQuotes = false
                }
            } else {
                field.append(ch)
            }
        } else {
            when {
                ch == '"' && field.isEmpty() -> inQuotes = true
                ch == ',' -> {
                    row.add(field.toString())
                    field.clear()
                }
                ch == '\r' || ch == '\n' -> {
                    if (ch == '\r' && i + 1 < s.length && s[i + 1] == '\n') i++
                    row.add(field.toString())
                    field.clear()
                    if (row.any { it.trim().isNotEmpty() }) rows.add(row.toList())
                    row.clear()
                }
                else -> field.append(ch)
            }
        }
        i++
    }
    if (field.isNotEmpty() || row.isNotEmpty()) {
        row.add(field.toString())
        if (row.any { it.trim().isNotEmpty() }) rows.add(row.toList())
    }
    if (rows.isEmpty()) return CsvParseResult(emptyList(), emptyList())
    val fields = rows[0].map { it.trim() }
    val data = rows.drop(1).map { cols ->
        val map = mutableMapOf<String, String>()
        fields.forEachIndexed { idx, h ->
            map[h] = cols.getOrElse(idx) { "" }
        }
        map
    }
    return CsvParseResult(fields, data)
}

@Suppress("DEPRECATION")
private fun htmlToPlainText(html: String): String {
    val cleaned = html
        .replace(Regex("<script[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), "")
        .replace(Regex("<style[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), "")
    val spanned = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        Html.fromHtml(cleaned, Html.FROM_HTML_MODE_LEGACY)
    } else {
        Html.fromHtml(cleaned)
    }
    return spanned.toString().replace("\r", "").trim()
}

private fun parseAnkiFront(raw: String): Pair<String, String> {
    var working = raw
    var hint = ""
    val spanRegex = Regex(
        """<span[^>]*class=["'][^"']*srs-hint[^"']*["'][^>]*>([\s\S]*?)</span>""",
        RegexOption.IGNORE_CASE
    )
    val spanMatch = spanRegex.find(working)
    if (spanMatch != null) {
        hint = htmlToPlainText(spanMatch.groupValues[1])
            .replace(Regex("""^\s*ヒント[:：]\s*"""), "")
            .trim()
        working = working.replaceRange(spanMatch.range, "")
    }
    var front = htmlToPlainText(working)
    if (hint.isEmpty()) {
        val hintLineRegex = Regex("""(?:^|\n)ヒント[:：]\s*(.+)$""")
        val lineMatch = hintLineRegex.find(front)
        if (lineMatch != null) {
            hint = lineMatch.groupValues[1].trim()
            front = front.substring(0, lineMatch.range.first).trim()
        }
    }
    return front to hint
}

private fun parseAnkiBack(raw: String): Triple<String, String, String> {
    val parts = raw.split(Regex("""<hr\s*/?>""", RegexOption.IGNORE_CASE))
    val back = htmlToPlainText(parts[0])
    var ex = ""
    var exZh = ""
    if (parts.size >= 2) {
        val rest = parts.drop(1).joinToString("<hr>")
        val exRegex = Regex(
            """<div[^>]*class=["'][^"']*srs-ex["'][^>]*>([\s\S]*?)</div>""",
            RegexOption.IGNORE_CASE
        )
        val zhRegex = Regex(
            """<div[^>]*class=["'][^"']*srs-ex-zh["'][^>]*>([\s\S]*?)</div>""",
            RegexOption.IGNORE_CASE
        )
        val exMatch = exRegex.find(rest)
        val zhMatch = zhRegex.find(rest)
        if (exMatch != null) {
            ex = htmlToPlainText(exMatch.groupValues[1])
            if (zhMatch != null) exZh = htmlToPlainText(zhMatch.groupValues[1])
        } else {
            val blockRegex = Regex("""<(?:div|p)[^>]*>([\s\S]*?)</(?:div|p)>""", RegexOption.IGNORE_CASE)
            val blocks = blockRegex.findAll(rest).map { htmlToPlainText(it.groupValues[1]) }
                .filter { it.isNotEmpty() }.toList()
            when {
                blocks.size >= 2 -> {
                    ex = blocks[0]
                    exZh = blocks[1]
                }
                blocks.size == 1 -> ex = blocks[0]
                else -> ex = htmlToPlainText(rest)
            }
        }
    }
    return Triple(back, ex, exZh)
}

private data class AnkiImportResult(val deckName: String, val cards: List<FlashCard>)

private fun parseAnkiTxt(rawText: String): AnkiImportResult {
    val lines = rawText.removePrefix("\uFEFF").split(Regex("""\r?\n"""))
    var deckName = ""
    var sep = "\t"
    var tagsCol = -1
    val metaCols = mutableSetOf<Int>()
    val cards = mutableListOf<FlashCard>()

    val deckHeaderRe = Regex("""^#deck:(.+)$""", RegexOption.IGNORE_CASE)
    val sepHeaderRe = Regex("""^#separator:(.+)$""", RegexOption.IGNORE_CASE)
    val tagsColRe = Regex("""^#tags column:(\d+)$""", RegexOption.IGNORE_CASE)
    val metaColRe = Regex("""^#(guid|notetype|deck) column:(\d+)$""", RegexOption.IGNORE_CASE)

    for (line in lines) {
        if (line.trim().isEmpty()) continue
        if (line.startsWith("#")) {
            deckHeaderRe.matchEntire(line)?.let { deckName = it.groupValues[1].trim() }
            sepHeaderRe.matchEntire(line)?.let {
                sep = when (it.groupValues[1].trim().lowercase(Locale.ROOT)) {
                    "tab", "\\t" -> "\t"
                    "comma" -> ","
                    "semicolon" -> ";"
                    "pipe" -> "|"
                    "colon" -> ":"
                    else -> "\t"
                }
            }
            tagsColRe.matchEntire(line)?.let {
                tagsCol = it.groupValues[1].toInt() - 1
                metaCols.add(tagsCol)
            }
            metaColRe.matchEntire(line)?.let {
                metaCols.add(it.groupValues[2].toInt() - 1)
            }
            continue
        }
        val cols = line.split(sep)
        val dataIdxs = cols.indices.filter { it !in metaCols }
        if (dataIdxs.size < 2) continue

        val rawFront = cols.getOrElse(dataIdxs[0]) { "" }
        val rawBack = cols.getOrElse(dataIdxs[1]) { "" }
        val rawTags = when {
            tagsCol >= 0 -> cols.getOrElse(tagsCol) { "" }
            dataIdxs.size >= 3 -> cols.getOrElse(dataIdxs[2]) { "" }
            else -> ""
        }

        val (front, hint) = parseAnkiFront(rawFront)
        val (back, ex, exZh) = parseAnkiBack(rawBack)
        if (front.isEmpty() || back.isEmpty()) continue

        val tags = rawTags.trim()
        val parts = tags.split(Regex("""\s+""")).filter { it.isNotEmpty() }
        cards.add(
            FlashCard(
                item = front.lineSequence().firstOrNull().orEmpty().take(24),
                category = parts.getOrElse(1) { "未分類" },
                type = parts.getOrElse(2) { "カード" },
                front = front,
                back = back,
                hint = hint,
                example = ex,
                exampleZh = exZh,
                tags = tags.ifEmpty { "取り込み" }
            )
        )
    }
    return AnkiImportResult(deckName, cards)
}

private fun escapeHtmlForAnki(s: String): String {
    return s.replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace(Regex("""\r?\n"""), "<br>")
}

private fun buildAnkiExportText(deck: List<FlashCard>, deckLabel: String): String {
    val sb = StringBuilder()
    sb.appendLine("#separator:tab")
    sb.appendLine("#html:true")
    sb.appendLine("#notetype:Basic")
    sb.appendLine("#deck:日本語作文::${deckLabel.ifBlank { "作文知識" }}")
    sb.appendLine("#tags column:3")
    for (c in deck) {
        val frontSb = StringBuilder(escapeHtmlForAnki(c.front))
        if (c.hint.isNotBlank()) {
            frontSb.append("""<br><span class="srs-hint" style="color:#888;font-size:0.85em;">ヒント: """)
            frontSb.append(escapeHtmlForAnki(c.hint))
            frontSb.append("</span>")
        }
        val backSb = StringBuilder(escapeHtmlForAnki(c.back))
        if (c.example.isNotBlank()) {
            backSb.append("""<hr><div class="srs-ex" style="font-family:serif;">""")
            backSb.append(escapeHtmlForAnki(c.example))
            backSb.append("</div>")
            if (c.exampleZh.isNotBlank()) {
                backSb.append("""<div class="srs-ex-zh" style="color:#888;font-size:0.85em;">""")
                backSb.append(escapeHtmlForAnki(c.exampleZh))
                backSb.append("</div>")
            }
        }
        val tags = c.tags.ifBlank { "作文知識" }.replace(Regex("""[\t\r\n]+"""), " ").trim()
        val line = listOf(frontSb.toString(), backSb.toString(), tags)
            .joinToString("\t") { it.replace("\t", " ") }
        sb.appendLine(line)
    }
    return sb.toString()
}

// ==================== 原生 Android TTS 封装（支持多引擎检测与切换） ====================

private data class TtsEngineOption(val pkg: String, val label: String)

private class AndroidTtsManager(
    context: Context,
    initialEnginePkg: String,
    private val onSpeakingChange: (String?) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var triedGoogleFallback = false

    var ready by mutableStateOf(false)
        private set
    var jaSupported by mutableStateOf(false)
        private set
    var engines by mutableStateOf<List<TtsEngineOption>>(emptyList())
        private set
    var activeEnginePkg by mutableStateOf(initialEnginePkg)
        private set
    var activeEngineLabel by mutableStateOf("")
        private set
    var jaVoices by mutableStateOf<List<Voice>>(emptyList())
        private set
    var statusText by mutableStateOf("音声エンジンを初期化しています...")
        private set

    init {
        initEngine(initialEnginePkg, allowAutoFallback = initialEnginePkg.isBlank())
    }

    fun switchEngine(enginePkg: String) {
        triedGoogleFallback = true
        initEngine(enginePkg, allowAutoFallback = false)
    }

    private fun initEngine(enginePkg: String, allowAutoFallback: Boolean) {
        ready = false
        jaSupported = false
        jaVoices = emptyList()
        statusText = "音声エンジンを初期化しています..."

        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null

        val listener = TextToSpeech.OnInitListener { status ->
            mainHandler.post {
                val engine = tts
                if (status == TextToSpeech.SUCCESS && engine != null) {
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {}
                        override fun onDone(utteranceId: String?) {
                            mainHandler.post { onSpeakingChange(null) }
                        }
                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            mainHandler.post { onSpeakingChange(null) }
                        }
                        override fun onError(utteranceId: String?, errorCode: Int) {
                            mainHandler.post { onSpeakingChange(null) }
                        }
                    })

                    val installed = try {
                        engine.engines.orEmpty().map { TtsEngineOption(it.name, it.label.ifBlank { it.name }) }
                    } catch (_: Exception) {
                        emptyList()
                    }
                    engines = installed

                    val resolvedPkg = enginePkg.ifBlank { engine.defaultEngine.orEmpty() }
                    activeEnginePkg = resolvedPkg
                    activeEngineLabel = installed.firstOrNull { it.pkg == resolvedPkg }?.label ?: resolvedPkg

                    val langResult = try {
                        engine.setLanguage(Locale.JAPANESE)
                    } catch (_: Exception) {
                        TextToSpeech.LANG_NOT_SUPPORTED
                    }
                    val okLang = langResult >= TextToSpeech.LANG_AVAILABLE

                    refreshVoicesInternal(engine, okLang)

                    if (allowAutoFallback && !triedGoogleFallback && !jaSupported) {
                        val googlePkg = "com.google.android.tts"
                        if (resolvedPkg != googlePkg && installed.any { it.pkg == googlePkg }) {
                            triedGoogleFallback = true
                            initEngine(googlePkg, allowAutoFallback = false)
                            return@post
                        }
                    }
                    ready = true
                } else {
                    statusText = "音声エンジンを初期化できませんでした。端末の TTS 設定を確認してください。"
                }
            }
        }

        try {
            tts = if (enginePkg.isNotBlank()) {
                TextToSpeech(appContext, listener, enginePkg)
            } else {
                TextToSpeech(appContext, listener)
            }
        } catch (_: Exception) {
            statusText = "この端末では音声読み上げを利用できません。"
        }
    }

    fun refreshVoices() {
        val engine = tts ?: return
        val okLang = try {
            engine.isLanguageAvailable(Locale.JAPANESE) >= TextToSpeech.LANG_AVAILABLE
        } catch (_: Exception) {
            false
        }
        refreshVoicesInternal(engine, okLang)
    }

    private fun refreshVoicesInternal(engine: TextToSpeech, okLang: Boolean) {
        val engineTag = if (activeEngineLabel.isNotBlank()) "[$activeEngineLabel] " else ""
        try {
            val all = engine.voices?.toList().orEmpty()
            val ja = all.filter { it.locale?.language.equals("ja", ignoreCase = true) }
                .sortedBy { it.name }
            jaVoices = ja
            jaSupported = okLang || ja.isNotEmpty()
            statusText = when {
                ja.isNotEmpty() -> "${engineTag}日本語音声 ${ja.size} 件を検出しました。"
                okLang -> "${engineTag}日本語の読み上げに対応しています(既定音声)。"
                else -> "${engineTag}日本語音声が見つかりません。別のエンジンを選ぶか、端末に日本語 TTS(Google 音声合成など)を導入してください。"
            }
        } catch (_: Exception) {
            jaVoices = emptyList()
            jaSupported = okLang
            statusText = if (okLang) {
                "${engineTag}日本語の読み上げに対応しています。"
            } else {
                "${engineTag}日本語音声の取得に失敗しました。端末の TTS 設定を確認してください。"
            }
        }
    }

    fun speak(text: String, prefs: TtsPrefs, targetTag: String) {
        val engine = tts ?: return
        if (!ready || text.isBlank()) return
        try {
            engine.stop()
            engine.setLanguage(Locale.JAPANESE)
            engine.setSpeechRate(prefs.rate.coerceIn(0.5f, 1.5f))
            if (prefs.voiceName.isNotBlank()) {
                jaVoices.firstOrNull { it.name == prefs.voiceName }?.let { engine.voice = it }
            }
            onSpeakingChange(targetTag)
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
        } catch (_: Exception) {
            onSpeakingChange(null)
        }
    }

    fun stop() {
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        onSpeakingChange(null)
    }

    fun shutdown() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
    }
}

private fun openSystemTtsSettings(context: Context): Boolean {
    return try {
        val intent = Intent("com.android.settings.TTS_SETTINGS").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    } catch (_: Exception) {
        try {
            val fallback = Intent(Settings.ACTION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
            true
        } catch (_: Exception) {
            false
        }
    }
}

// ==================== 状态控制器与持久化 ====================

private class SrsController(context: Context) {
    private val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    var deck by mutableStateOf<List<FlashCard>>(emptyList())
    var deckLabel by mutableStateOf(DEFAULT_LESSON)
    var isCustomDeck by mutableStateOf(false)

    val sched = mutableStateMapOf<String, CardSchedule>()

    var filterCategory by mutableStateOf("all")
    var filterType by mutableStateOf("all")

    var currentCard by mutableStateOf<FlashCard?>(null)
    var answerShown by mutableStateOf(false)
    var hintShown by mutableStateOf(false)

    var cramMode by mutableStateOf(false)
    private var cramQueue = mutableListOf<FlashCard>()
    var cramRemaining by mutableStateOf(0)

    var finishedCram by mutableStateOf(false)
    var session by mutableStateOf(SessionStats())
    var quote by mutableStateOf(QUOTES.first())

    val undoStack = mutableStateListOf<UndoSnapshot>()

    var ttsPrefs by mutableStateOf(TtsPrefs())
    var toastMessage by mutableStateOf<String?>(null)
    var dialogRequest by mutableStateOf<DialogRequest?>(null)

    var countNew by mutableStateOf(0)
    var countDue by mutableStateOf(0)
    var countDone by mutableStateOf(0)
    var progressRatio by mutableStateOf(0f)
    var nextUpcomingDue by mutableStateOf<Long?>(null)

    init {
        boot()
    }

    private fun boot() {
        var loadedCustom = false
        try {
            val rawMeta = prefs.getString(KEY_META, null)
            if (rawMeta != null) {
                val meta = JSONObject(rawMeta)
                meta.optJSONObject("tts")?.let { t ->
                    ttsPrefs = TtsPrefs(
                        enginePkg = t.optString("enginePkg", ""),
                        voiceName = t.optString("voiceName", ""),
                        rate = t.optDouble("rate", 0.95).toFloat().coerceIn(0.5f, 1.5f),
                        autoSpeak = t.optBoolean("autoSpeak", false)
                    )
                }
                filterCategory = meta.optString("fCat", "all").ifBlank { "all" }
                filterType = meta.optString("fTyp", "all").ifBlank { "all" }
                if (meta.optBoolean("isCustomDeck", false)) {
                    val customObj = meta.optJSONObject("customDeck")
                    val rowsArr = customObj?.optJSONArray("rows")
                    if (customObj != null && rowsArr != null && rowsArr.length() > 0) {
                        val parsed = mutableListOf<FlashCard>()
                        for (i in 0 until rowsArr.length()) {
                            val o = rowsArr.optJSONObject(i) ?: continue
                            parsed.add(
                                FlashCard(
                                    item = o.optString("項目", ""),
                                    category = o.optString("カテゴリ", "未分類"),
                                    type = o.optString("タイプ", "カード"),
                                    front = o.optString("表面", ""),
                                    back = o.optString("裏面", ""),
                                    hint = o.optString("ヒント", ""),
                                    example = o.optString("例文", ""),
                                    exampleZh = o.optString("例文訳", ""),
                                    tags = o.optString("タグ", "")
                                )
                            )
                        }
                        if (parsed.isNotEmpty()) {
                            deck = assignCardKeys(parsed)
                            deckLabel = customObj.optString("label", "取り込みデッキ")
                            isCustomDeck = true
                            loadedCustom = true
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }

        if (!loadedCustom) {
            deck = buildDefaultDeck()
            deckLabel = DEFAULT_LESSON
            isCustomDeck = false
        }
        sanitizeFilters()
        loadSched()
        advanceNext()
    }

    fun categories(): List<String> = deck.map { it.category.ifBlank { "未分類" } }.distinct()
    fun types(): List<String> = deck.map { it.type.ifBlank { "カード" } }.distinct()

    fun filteredDeck(): List<FlashCard> = deck.filter { card ->
        val cat = card.category.ifBlank { "未分類" }
        val typ = card.type.ifBlank { "カード" }
        (filterCategory == "all" || cat == filterCategory) &&
            (filterType == "all" || typ == filterType)
    }

    private fun sanitizeFilters() {
        val cats = categories().toSet()
        val typs = types().toSet()
        if (filterCategory != "all" && filterCategory !in cats) filterCategory = "all"
        if (filterType != "all" && filterType !in typs) filterType = "all"
    }

    fun stateOf(card: FlashCard): CardSchedule {
        return sched[card.key] ?: CardSchedule()
    }

    private fun schedPrefKey(): String = KEY_SCHED_PREFIX + deckFingerprint(deck)

    private fun saveSched() {
        try {
            val root = JSONObject()
            for ((k, v) in sched) {
                val o = JSONObject()
                o.put("st", v.st)
                o.put("step", v.step)
                o.put("ease", v.ease)
                o.put("ivl", v.ivl)
                o.put("due", v.due)
                o.put("reps", v.reps)
                o.put("lapses", v.lapses)
                root.put(k, o)
            }
            prefs.edit().putString(schedPrefKey(), root.toString()).apply()
        } catch (_: Exception) {
        }
    }

    private fun loadSched() {
        sched.clear()
        try {
            val raw = prefs.getString(schedPrefKey(), null) ?: return
            val root = JSONObject(raw)
            val keys = root.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val o = root.optJSONObject(k) ?: continue
                sched[k] = CardSchedule(
                    st = o.optString("st", "new"),
                    step = o.optInt("step", 0),
                    ease = o.optDouble("ease", 2.5),
                    ivl = o.optInt("ivl", 0),
                    due = o.optLong("due", 0L),
                    reps = o.optInt("reps", 0),
                    lapses = o.optInt("lapses", 0)
                )
            }
        } catch (_: Exception) {
        }
    }

    fun saveMeta() {
        try {
            val meta = JSONObject()
            val ttsObj = JSONObject().apply {
                put("enginePkg", ttsPrefs.enginePkg)
                put("voiceName", ttsPrefs.voiceName)
                put("rate", ttsPrefs.rate.toDouble())
                put("autoSpeak", ttsPrefs.autoSpeak)
            }
            meta.put("tts", ttsObj)
            meta.put("fCat", filterCategory)
            meta.put("fTyp", filterType)
            meta.put("isCustomDeck", isCustomDeck)
            if (isCustomDeck) {
                val rowsArr = JSONArray()
                for (c in deck) {
                    rowsArr.put(JSONObject().apply {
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
                meta.put("customDeck", JSONObject().apply {
                    put("label", deckLabel)
                    put("rows", rowsArr)
                })
            }
            prefs.edit().putString(KEY_META, meta.toString()).apply()
        } catch (_: Exception) {
        }
    }

    fun updateCounts() {
        val t = System.currentTimeMillis()
        val list = filteredDeck()
        var n = 0
        var d = 0
        var done = 0
        val upcoming = mutableListOf<Long>()
        for (c in list) {
            val s = stateOf(c)
            when {
                s.st == "new" -> n++
                s.st == "lrn" || s.st == "relrn" || s.due <= t -> {
                    d++
                    if (s.due > t) upcoming.add(s.due)
                }
                else -> {
                    done++
                    upcoming.add(s.due)
                }
            }
        }
        countNew = n
        countDue = d
        countDone = done
        progressRatio = if (list.isNotEmpty()) done.toFloat() / list.size.toFloat() else 0f
        nextUpcomingDue = upcoming.minOrNull()
    }

    fun advanceNext() {
        if (cramMode) {
            updateCounts()
            cramRemaining = cramQueue.size
            if (cramQueue.isEmpty()) {
                cramMode = false
                finishedCram = true
                currentCard = null
                answerShown = false
                hintShown = false
                quote = QUOTES.random()
                return
            }
            currentCard = cramQueue.first()
            answerShown = false
            hintShown = false
            return
        }

        val t = System.currentTimeMillis()
        val list = filteredDeck()
        val lrnDue = mutableListOf<FlashCard>()
        val lrnSoon = mutableListOf<FlashCard>()
        val revDue = mutableListOf<FlashCard>()
        val nw = mutableListOf<FlashCard>()

        for (c in list) {
            val s = stateOf(c)
            when {
                s.st == "new" -> nw.add(c)
                s.st == "lrn" || s.st == "relrn" -> {
                    if (s.due <= t) lrnDue.add(c)
                    else if (s.due <= t + LEARN_AHEAD_MS) lrnSoon.add(c)
                }
                s.due <= t -> revDue.add(c)
            }
        }
        lrnDue.sortBy { stateOf(it).due }
        lrnSoon.sortBy { stateOf(it).due }
        revDue.sortBy { stateOf(it).due }

        val mainQueue = lrnDue + revDue + nw
        val finalQueue = if (mainQueue.isNotEmpty()) mainQueue else lrnSoon

        updateCounts()
        if (finalQueue.isEmpty()) {
            finishedCram = false
            currentCard = null
            answerShown = false
            hintShown = false
            quote = QUOTES.random()
            return
        }
        currentCard = finalQueue.first()
        answerShown = false
        hintShown = false
    }

    fun setFilters(cat: String, typ: String) {
        filterCategory = cat
        filterType = typ
        cramMode = false
        cramQueue.clear()
        cramRemaining = 0
        undoStack.clear()
        session = SessionStats()
        saveMeta()
        advanceNext()
    }

    fun revealAnswer() {
        if (currentCard != null && !answerShown) {
            answerShown = true
        }
    }

    fun gradeCurrent(g: Grade) {
        val card = currentCard ?: return
        if (!answerShown) return

        undoStack.add(
            UndoSnapshot(
                cramMode = cramMode,
                card = card,
                key = card.key,
                prevState = stateOf(card),
                prevSession = session,
                prevCramQueue = if (cramMode) cramQueue.toList() else null
            )
        )
        if (undoStack.size > 30) undoStack.removeAt(0)

        session = session.copy(
            again = session.again + if (g == Grade.AGAIN) 1 else 0,
            hard = session.hard + if (g == Grade.HARD) 1 else 0,
            good = session.good + if (g == Grade.GOOD) 1 else 0,
            easy = session.easy + if (g == Grade.EASY) 1 else 0,
            reviewed = session.reviewed + 1
        )

        if (cramMode) {
            if (cramQueue.isNotEmpty()) {
                val item = cramQueue.removeAt(0)
                if (g == Grade.AGAIN) cramQueue.add(item)
            }
            advanceNext()
            return
        }

        sched[card.key] = applyGrade(stateOf(card), g)
        saveSched()
        advanceNext()
    }

    fun undoLast() {
        if (undoStack.isEmpty()) return
        val snap = undoStack.removeAt(undoStack.lastIndex)
        cramMode = snap.cramMode
        sched[snap.key] = snap.prevState
        session = snap.prevSession
        if (cramMode && snap.prevCramQueue != null) {
            cramQueue = snap.prevCramQueue.toMutableList()
            cramRemaining = cramQueue.size
        }
        currentCard = snap.card
        answerShown = false
        hintShown = false
        saveSched()
        updateCounts()
    }

    fun startCramMode() {
        val list = filteredDeck()
        if (list.isEmpty()) return
        cramMode = true
        cramQueue = list.toMutableList()
        cramRemaining = cramQueue.size
        undoStack.clear()
        session = SessionStats()
        advanceNext()
    }

    fun exitCramMode() {
        cramMode = false
        cramQueue.clear()
        cramRemaining = 0
        undoStack.clear()
        advanceNext()
    }

    fun adoptDeck(rows: List<FlashCard>, label: String, custom: Boolean) {
        deck = assignCardKeys(rows)
        deckLabel = label.replace(Regex("""\.(csv|txt)$""", RegexOption.IGNORE_CASE), "")
            .ifBlank { DEFAULT_LESSON }
        isCustomDeck = custom
        filterCategory = "all"
        filterType = "all"
        cramMode = false
        cramQueue.clear()
        cramRemaining = 0
        undoStack.clear()
        session = SessionStats()
        loadSched()
        saveMeta()
        advanceNext()
    }

    fun resetCurrentDeckProgress() {
        sched.clear()
        cramMode = false
        cramQueue.clear()
        cramRemaining = 0
        undoStack.clear()
        session = SessionStats()
        prefs.edit().remove(schedPrefKey()).apply()
        advanceNext()
        showToast("学習履歴を消去しました。")
    }

    fun showToast(msg: String) {
        toastMessage = msg
    }

    fun updateTtsPrefs(newPrefs: TtsPrefs) {
        ttsPrefs = newPrefs
        saveMeta()
    }
}

// ==================== 轻量自绘矢量图标（零图标库依赖） ====================

private enum class SrsIcon {
    SEED, ROTATE, CHECK, UNDO, SPEAKER, IMPORT, EXPORT, CSV, INFO, BULB, EYE, TRASH, CHEVRON, LAYERS, PLAY
}

@Composable
private fun SrsVectorIcon(
    icon: SrsIcon,
    tint: Color,
    modifier: Modifier = Modifier.size(18.dp),
    rotated: Boolean = false
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = max(1.6f, w * 0.095f)
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

        when (icon) {
            SrsIcon.SEED -> {
                drawLine(tint, Offset(w * 0.5f, h * 0.88f), Offset(w * 0.5f, h * 0.45f), sw, StrokeCap.Round)
                val leftLeaf = Path().apply {
                    moveTo(w * 0.5f, h * 0.52f)
                    cubicTo(w * 0.5f, h * 0.25f, w * 0.25f, h * 0.16f, w * 0.14f, h * 0.20f)
                    cubicTo(w * 0.14f, h * 0.40f, w * 0.28f, h * 0.54f, w * 0.5f, h * 0.52f)
                }
                val rightLeaf = Path().apply {
                    moveTo(w * 0.5f, h * 0.60f)
                    cubicTo(w * 0.5f, h * 0.36f, w * 0.72f, h * 0.26f, w * 0.86f, h * 0.28f)
                    cubicTo(w * 0.84f, h * 0.48f, w * 0.68f, h * 0.60f, w * 0.5f, h * 0.60f)
                }
                drawPath(leftLeaf, tint, style = stroke)
                drawPath(rightLeaf, tint, style = stroke)
            }
            SrsIcon.ROTATE -> {
                drawArc(
                    color = tint,
                    startAngle = 35f,
                    sweepAngle = 290f,
                    useCenter = false,
                    topLeft = Offset(w * 0.14f, h * 0.14f),
                    size = Size(w * 0.72f, h * 0.72f),
                    style = stroke
                )
                val arrow = Path().apply {
                    moveTo(w * 0.86f, h * 0.15f)
                    lineTo(w * 0.86f, h * 0.40f)
                    lineTo(w * 0.62f, h * 0.40f)
                }
                drawPath(arrow, tint, style = stroke)
            }
            SrsIcon.CHECK -> {
                val p = Path().apply {
                    moveTo(w * 0.18f, h * 0.52f)
                    lineTo(w * 0.40f, h * 0.74f)
                    lineTo(w * 0.84f, h * 0.26f)
                }
                drawPath(p, tint, style = stroke)
            }
            SrsIcon.UNDO -> {
                val head = Path().apply {
                    moveTo(w * 0.38f, h * 0.20f)
                    lineTo(w * 0.16f, h * 0.40f)
                    lineTo(w * 0.38f, h * 0.60f)
                }
                drawPath(head, tint, style = stroke)
                val body = Path().apply {
                    moveTo(w * 0.18f, h * 0.40f)
                    lineTo(w * 0.62f, h * 0.40f)
                    cubicTo(w * 0.86f, h * 0.40f, w * 0.86f, h * 0.82f, w * 0.60f, h * 0.82f)
                    lineTo(w * 0.44f, h * 0.82f)
                }
                drawPath(body, tint, style = stroke)
            }
            SrsIcon.SPEAKER -> {
                val body = Path().apply {
                    moveTo(w * 0.12f, h * 0.38f)
                    lineTo(w * 0.28f, h * 0.38f)
                    lineTo(w * 0.48f, h * 0.20f)
                    lineTo(w * 0.48f, h * 0.80f)
                    lineTo(w * 0.28f, h * 0.62f)
                    lineTo(w * 0.12f, h * 0.62f)
                    close()
                }
                drawPath(body, tint, style = stroke)
                drawArc(
                    color = tint, startAngle = -45f, sweepAngle = 90f, useCenter = false,
                    topLeft = Offset(w * 0.46f, h * 0.30f), size = Size(w * 0.26f, h * 0.40f), style = stroke
                )
                drawArc(
                    color = tint, startAngle = -50f, sweepAngle = 100f, useCenter = false,
                    topLeft = Offset(w * 0.52f, h * 0.18f), size = Size(w * 0.36f, h * 0.64f), style = stroke
                )
            }
            SrsIcon.IMPORT, SrsIcon.EXPORT -> {
                val doc = Path().apply {
                    moveTo(w * 0.22f, h * 0.12f)
                    lineTo(w * 0.60f, h * 0.12f)
                    lineTo(w * 0.80f, h * 0.32f)
                    lineTo(w * 0.80f, h * 0.88f)
                    lineTo(w * 0.22f, h * 0.88f)
                    close()
                }
                drawPath(doc, tint, style = stroke)
                drawLine(tint, Offset(w * 0.50f, h * 0.46f), Offset(w * 0.50f, h * 0.76f), sw, StrokeCap.Round)
                val arr = Path().apply {
                    if (icon == SrsIcon.IMPORT) {
                        // 导入（上传）：向上箭头 ↑
                        moveTo(w * 0.36f, h * 0.58f)
                        lineTo(w * 0.50f, h * 0.44f)
                        lineTo(w * 0.64f, h * 0.58f)
                    } else {
                        // 导出（下载）：向下箭头 ↓
                        moveTo(w * 0.36f, h * 0.62f)
                        lineTo(w * 0.50f, h * 0.76f)
                        lineTo(w * 0.64f, h * 0.62f)
                    }
                }
                drawPath(arr, tint, style = stroke)
            }
            SrsIcon.CSV -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.14f, h * 0.14f),
                    size = Size(w * 0.72f, h * 0.72f),
                    cornerRadius = CornerRadius(w * 0.1f, w * 0.1f),
                    style = stroke
                )
                drawLine(tint, Offset(w * 0.14f, h * 0.38f), Offset(w * 0.86f, h * 0.38f), sw)
                drawLine(tint, Offset(w * 0.14f, h * 0.62f), Offset(w * 0.86f, h * 0.62f), sw)
                drawLine(tint, Offset(w * 0.42f, h * 0.14f), Offset(w * 0.42f, h * 0.86f), sw)
            }
            SrsIcon.INFO -> {
                drawCircle(tint, radius = w * 0.40f, style = stroke)
                drawLine(tint, Offset(w * 0.50f, h * 0.46f), Offset(w * 0.50f, h * 0.70f), sw, StrokeCap.Round)
                drawCircle(tint, radius = sw * 0.65f, center = Offset(w * 0.50f, h * 0.32f))
            }
            SrsIcon.BULB -> {
                drawArc(
                    color = tint, startAngle = 140f, sweepAngle = 260f, useCenter = false,
                    topLeft = Offset(w * 0.22f, h * 0.12f), size = Size(w * 0.56f, h * 0.56f), style = stroke
                )
                drawLine(tint, Offset(w * 0.36f, h * 0.72f), Offset(w * 0.64f, h * 0.72f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.40f, h * 0.86f), Offset(w * 0.60f, h * 0.86f), sw, StrokeCap.Round)
            }
            SrsIcon.EYE -> {
                val p = Path().apply {
                    moveTo(w * 0.10f, h * 0.50f)
                    cubicTo(w * 0.26f, h * 0.22f, w * 0.74f, h * 0.22f, w * 0.90f, h * 0.50f)
                    cubicTo(w * 0.74f, h * 0.78f, w * 0.26f, h * 0.78f, w * 0.10f, h * 0.50f)
                }
                drawPath(p, tint, style = stroke)
                drawCircle(tint, radius = w * 0.14f, style = stroke)
            }
            SrsIcon.TRASH -> {
                drawLine(tint, Offset(w * 0.16f, h * 0.26f), Offset(w * 0.84f, h * 0.26f), sw, StrokeCap.Round)
                val body = Path().apply {
                    moveTo(w * 0.24f, h * 0.26f)
                    lineTo(w * 0.30f, h * 0.86f)
                    lineTo(w * 0.70f, h * 0.86f)
                    lineTo(w * 0.76f, h * 0.26f)
                }
                drawPath(body, tint, style = stroke)
                drawLine(tint, Offset(w * 0.38f, h * 0.14f), Offset(w * 0.62f, h * 0.14f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.42f, h * 0.44f), Offset(w * 0.44f, h * 0.72f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.58f, h * 0.44f), Offset(w * 0.56f, h * 0.72f), sw, StrokeCap.Round)
            }
            SrsIcon.CHEVRON -> {
                val p = Path().apply {
                    if (rotated) {
                        moveTo(w * 0.24f, h * 0.64f)
                        lineTo(w * 0.50f, h * 0.36f)
                        lineTo(w * 0.76f, h * 0.64f)
                    } else {
                        moveTo(w * 0.24f, h * 0.36f)
                        lineTo(w * 0.50f, h * 0.64f)
                        lineTo(w * 0.76f, h * 0.36f)
                    }
                }
                drawPath(p, tint, style = stroke)
            }
            SrsIcon.LAYERS -> {
                val top = Path().apply {
                    moveTo(w * 0.50f, h * 0.14f)
                    lineTo(w * 0.86f, h * 0.34f)
                    lineTo(w * 0.50f, h * 0.54f)
                    lineTo(w * 0.14f, h * 0.34f)
                    close()
                }
                val mid = Path().apply {
                    moveTo(w * 0.14f, h * 0.54f)
                    lineTo(w * 0.50f, h * 0.72f)
                    lineTo(w * 0.86f, h * 0.54f)
                }
                val bot = Path().apply {
                    moveTo(w * 0.14f, h * 0.72f)
                    lineTo(w * 0.50f, h * 0.90f)
                    lineTo(w * 0.86f, h * 0.72f)
                }
                drawPath(top, tint, style = stroke)
                drawPath(mid, tint, style = stroke)
                drawPath(bot, tint, style = stroke)
            }
            SrsIcon.PLAY -> {
                val p = Path().apply {
                    moveTo(w * 0.26f, h * 0.18f)
                    lineTo(w * 0.84f, h * 0.50f)
                    lineTo(w * 0.26f, h * 0.82f)
                    close()
                }
                drawPath(p, tint)
            }
        }
    }
}

// ==================== Activity 入口 ====================

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = SrsColors.Ai,
                    secondary = SrsColors.Midori,
                    background = SrsColors.Paper,
                    surface = SrsColors.Panel,
                    onBackground = SrsColors.Ink,
                    onSurface = SrsColors.Ink
                )
            ) {
                SrsAppScreen()
            }
        }
    }
}

// ==================== 主界面 ====================

@Composable
private fun SrsAppScreen() {
    val context = LocalContext.current
    val ctrl = remember { SrsController(context) }

    var speakingTarget by remember { mutableStateOf<String?>(null) }
    val ttsManager = remember {
        AndroidTtsManager(context, ctrl.ttsPrefs.enginePkg) { target -> speakingTarget = target }
    }
    DisposableEffect(Unit) {
        onDispose { ttsManager.shutdown() }
    }

    var filterExpanded by remember { mutableStateOf(false) }
    var showHelpDialog by remember { mutableStateOf(false) }
    var showTtsDialog by remember { mutableStateOf(false) }

    LaunchedEffect(ctrl.currentCard?.key, ctrl.answerShown, ctrl.ttsPrefs.autoSpeak, ttsManager.ready) {
        val card = ctrl.currentCard ?: return@LaunchedEffect
        if (ctrl.ttsPrefs.autoSpeak && ttsManager.ready) {
            if (ctrl.answerShown) {
                ttsManager.speak(card.back, ctrl.ttsPrefs, "back")
            } else {
                ttsManager.speak(card.front, ctrl.ttsPrefs, "front")
            }
        }
    }

    LaunchedEffect(ctrl.currentCard, ctrl.nextUpcomingDue) {
        if (ctrl.currentCard == null) {
            val due = ctrl.nextUpcomingDue ?: return@LaunchedEffect
            val wait = due - System.currentTimeMillis()
            if (wait in 1L..(2L * 60L * MIN_MS)) {
                delay(wait + 500L)
                ctrl.advanceNext()
            }
        }
    }

    LaunchedEffect(ctrl.toastMessage) {
        if (ctrl.toastMessage != null) {
            delay(2800L)
            ctrl.toastMessage = null
        }
    }

    val csvPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val text = readUriText(context, uri)
            val parsed = parseCsv(text)
            val missing = REQUIRED_CSV_COLUMNS.filter { it !in parsed.fields }
            if (missing.isNotEmpty()) {
                ctrl.dialogRequest = DialogRequest(
                    title = "CSV 読み込みエラー",
                    message = "CSV のヘッダに不足している列があります: ${missing.joinToString(", ")}\n現在のデッキを維持します。"
                )
                return@rememberLauncherForActivityResult
            }
            val validCards = parsed.data.mapNotNull { row ->
                val front = row["表面"].orEmpty().trim()
                val back = row["裏面"].orEmpty().trim()
                if (front.isEmpty() || back.isEmpty()) null
                else FlashCard(
                    item = row["項目"].orEmpty(),
                    category = row["カテゴリ"].orEmpty().ifBlank { "未分類" },
                    type = row["タイプ"].orEmpty().ifBlank { "カード" },
                    front = front,
                    back = back,
                    hint = row["ヒント"].orEmpty(),
                    example = row["例文"].orEmpty(),
                    exampleZh = row["例文訳"].orEmpty(),
                    tags = row["タグ"].orEmpty()
                )
            }
            if (validCards.isEmpty()) {
                ctrl.dialogRequest = DialogRequest(
                    title = "CSV 読み込みエラー",
                    message = "有効な行がありません(表面・裏面は必須)。現在のデッキを維持します。"
                )
                return@rememberLauncherForActivityResult
            }
            ttsManager.stop()
            val fileName = getDisplayName(context, uri) ?: "CSV デッキ"
            ctrl.adoptDeck(validCards, fileName, custom = true)
            ctrl.showToast("CSV から ${validCards.size} 枚を読み込みました。")
        } catch (_: Exception) {
            ctrl.dialogRequest = DialogRequest(
                title = "読み込みエラー",
                message = "ファイルを読み込めませんでした。UTF-8 の CSV か確認してください。"
            )
        }
    }

    val ankiInPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val text = readUriText(context, uri)
            val res = parseAnkiTxt(text)
            if (res.cards.isEmpty()) {
                ctrl.dialogRequest = DialogRequest(
                    title = "Anki 取り込みエラー",
                    message = "取り込めるノートがありません。\nAnki の「書き出し」で『メモをテキスト形式で』を選び、タブ区切りの .txt を指定してください。"
                )
                return@rememberLauncherForActivityResult
            }
            ttsManager.stop()
            val label = res.deckName.ifBlank { getDisplayName(context, uri) ?: "Anki デッキ" }
            ctrl.adoptDeck(res.cards, label, custom = true)
            ctrl.showToast("Anki 形式から ${res.cards.size} 枚を取り込みました。")
        } catch (_: Exception) {
            ctrl.dialogRequest = DialogRequest(
                title = "読み込みエラー",
                message = "ファイルを読み込めませんでした。"
            )
        }
    }

    val ankiOutPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val content = buildAnkiExportText(ctrl.deck, ctrl.deckLabel)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
            }
            ctrl.showToast("Anki 取込用ファイルを書き出しました。")
        } catch (_: Exception) {
            ctrl.dialogRequest = DialogRequest(
                title = "書き出しエラー",
                message = "ファイルを保存できませんでした。"
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SrsColors.Paper)
            .safeDrawingPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            HeaderSection(
                ctrl = ctrl,
                filterExpanded = filterExpanded,
                onToggleFilter = { filterExpanded = !filterExpanded },
                onUndo = {
                    ttsManager.stop()
                    ctrl.undoLast()
                },
                onOpenTts = {
                    ttsManager.refreshVoices()
                    showTtsDialog = true
                },
                onImportAnki = { ankiInPicker.launch(arrayOf("*/*")) },
                onExportAnki = { ankiOutPicker.launch("anki_import.txt") },
                onImportCsv = { csvPicker.launch(arrayOf("*/*")) },
                onOpenHelp = { showHelpDialog = true }
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                val card = ctrl.currentCard
                if (card != null) {
                    FlashCardStage(
                        ctrl = ctrl,
                        card = card,
                        speakingTarget = speakingTarget,
                        onSpeakFront = { ttsManager.speak(card.front, ctrl.ttsPrefs, "front") },
                        onSpeakBack = { ttsManager.speak(card.back, ctrl.ttsPrefs, "back") },
                        onSpeakExample = { ttsManager.speak(card.example, ctrl.ttsPrefs, "example") },
                        onExitCram = {
                            ttsManager.stop()
                            ctrl.exitCramMode()
                        },
                        onGrade = { g ->
                            ttsManager.stop()
                            ctrl.gradeCurrent(g)
                        }
                    )
                } else {
                    DoneViewStage(
                        ctrl = ctrl,
                        onResetRequest = {
                            ctrl.dialogRequest = DialogRequest(
                                title = "学習履歴の消去",
                                message = "現在のデッキの学習履歴(間隔・到期日)をすべて消去します。よろしいですか。",
                                confirmMode = true,
                                danger = true,
                                okLabel = "消去する",
                                onConfirm = {
                                    ttsManager.stop()
                                    ctrl.resetCurrentDeckProgress()
                                }
                            )
                        }
                    )
                }
            }
        }

        ctrl.toastMessage?.let { msg ->
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 20.dp, start = 16.dp, end = 16.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(SrsColors.Ink)
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Text(
                    text = msg,
                    color = SrsColors.Panel,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }
        }
    }

    if (showHelpDialog) {
        HelpAndDeckDialog(
            ctrl = ctrl,
            onDismiss = { showHelpDialog = false },
            onRestoreDefault = {
                showHelpDialog = false
                ctrl.dialogRequest = DialogRequest(
                    title = "既定デッキに戻す",
                    message = "内蔵の「第七課 描写文」既定デッキに戻しますか。(外部デッキの学習履歴は保持されます)",
                    confirmMode = true,
                    okLabel = "戻す",
                    onConfirm = {
                        ttsManager.stop()
                        ctrl.adoptDeck(buildDefaultDeck(), DEFAULT_LESSON, custom = false)
                        ctrl.showToast("内蔵の既定デッキに戻しました。")
                    }
                )
            },
            onResetDeck = {
                showHelpDialog = false
                ctrl.dialogRequest = DialogRequest(
                    title = "学習履歴の消去",
                    message = "現在のデッキの学習履歴(間隔・到期日)をすべて消去します。よろしいですか。",
                    confirmMode = true,
                    danger = true,
                    okLabel = "消去する",
                    onConfirm = {
                        ttsManager.stop()
                        ctrl.resetCurrentDeckProgress()
                    }
                )
            }
        )
    }

    if (showTtsDialog) {
        TtsSettingsDialog(
            ttsManager = ttsManager,
            prefs = ctrl.ttsPrefs,
            onEngineSelect = { pkg ->
                ctrl.updateTtsPrefs(ctrl.ttsPrefs.copy(enginePkg = pkg, voiceName = ""))
                ttsManager.switchEngine(pkg)
            },
            onPrefsChange = { ctrl.updateTtsPrefs(it) },
            onTestSpeak = {
                ttsManager.speak(
                    "桜の花びらがヒラヒラと舞い、地面にピンク色の花の雪が積もります。",
                    ctrl.ttsPrefs,
                    "test"
                )
            },
            onOpenSystemSettings = {
                if (!openSystemTtsSettings(context)) {
                    ctrl.showToast("端末の「設定」からテキスト読み上げを開いてください。")
                }
            },
            onDismiss = { showTtsDialog = false }
        )
    }

    ctrl.dialogRequest?.let { req ->
        AlertDialog(
            onDismissRequest = { ctrl.dialogRequest = null },
            containerColor = SrsColors.Panel,
            title = {
                Text(
                    text = req.title,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    color = SrsColors.Ink
                )
            },
            text = {
                Text(
                    text = req.message,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    color = SrsColors.Ink
                )
            },
            dismissButton = if (req.confirmMode) {
                {
                    OutlinedButton(
                        onClick = { ctrl.dialogRequest = null },
                        border = BorderStroke(1.5.dp, SrsColors.Ink),
                        shape = RoundedCornerShape(9.dp)
                    ) {
                        Text("キャンセル", color = SrsColors.Ink, fontWeight = FontWeight.Bold)
                    }
                }
            } else null,
            confirmButton = {
                OutlinedButton(
                    onClick = {
                        val action = req.onConfirm
                        ctrl.dialogRequest = null
                        action?.invoke()
                    },
                    border = BorderStroke(1.5.dp, if (req.danger) SrsColors.Shu else SrsColors.Ink),
                    shape = RoundedCornerShape(9.dp)
                ) {
                    Text(
                        text = req.okLabel,
                        color = if (req.danger) SrsColors.Shu else SrsColors.Ink,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        )
    }
}

// ==================== 顶栏与双层折叠筛选 ====================

@Composable
private fun HeaderSection(
    ctrl: SrsController,
    filterExpanded: Boolean,
    onToggleFilter: () -> Unit,
    onUndo: () -> Unit,
    onOpenTts: () -> Unit,
    onImportAnki: () -> Unit,
    onExportAnki: () -> Unit,
    onImportCsv: () -> Unit,
    onOpenHelp: () -> Unit
) {
    val fullTitle = "作文知識 SRS — ${ctrl.deckLabel}"
    var titleFontSize by remember(fullTitle) { mutableStateOf(15.5f) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SrsColors.Panel)
    ) {
        // 第 1 行：自适应单行标题（确保在任意屏幕与字体缩放下完整显示）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp)
        ) {
            Text(
                text = fullTitle,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.ExtraBold,
                fontSize = titleFontSize.sp,
                color = SrsColors.Ink,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { result ->
                    if (result.hasVisualOverflow && titleFontSize > 11f) {
                        titleFontSize -= 0.5f
                    }
                }
            )
        }

        // 第 2 行：全部 6 个功能按键等宽均匀排布（含“功能说明”按键，比例适中不裁切）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ToolbarIconButton(
                icon = SrsIcon.UNDO,
                enabled = ctrl.undoStack.isNotEmpty(),
                modifier = Modifier.weight(1f),
                onClick = onUndo
            )
            ToolbarIconButton(
                icon = SrsIcon.SPEAKER,
                modifier = Modifier.weight(1f),
                onClick = onOpenTts
            )
            ToolbarIconButton(
                icon = SrsIcon.IMPORT,
                borderColor = SrsColors.Murasaki,
                tintColor = SrsColors.Murasaki,
                modifier = Modifier.weight(1f),
                onClick = onImportAnki
            )
            ToolbarIconButton(
                icon = SrsIcon.EXPORT,
                modifier = Modifier.weight(1f),
                onClick = onExportAnki
            )
            ToolbarIconButton(
                icon = SrsIcon.CSV,
                modifier = Modifier.weight(1f),
                onClick = onImportCsv
            )
            ToolbarIconButton(
                icon = SrsIcon.INFO,
                borderColor = SrsColors.Ai,
                tintColor = SrsColors.Ai,
                modifier = Modifier.weight(1f),
                onClick = onOpenHelp
            )
        }

        // 第 3 行：左侧 3 个进度计数徽章 + 右侧絞り込み折りたたみ开关
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            val summary = buildList {
                if (ctrl.filterCategory != "all") add(ctrl.filterCategory)
                if (ctrl.filterType != "all") add(ctrl.filterType)
            }.joinToString(" / ").ifEmpty { "すべて" }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    CountPill(SrsIcon.SEED, ctrl.countNew, SrsColors.Ai)
                    CountPill(SrsIcon.ROTATE, ctrl.countDue, SrsColors.Shu)
                    CountPill(SrsIcon.CHECK, ctrl.countDone, SrsColors.Midori)
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(SrsColors.White)
                        .border(1.5.dp, SrsColors.Line, RoundedCornerShape(8.dp))
                        .clickable(onClick = onToggleFilter)
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        SrsVectorIcon(SrsIcon.LAYERS, SrsColors.Ink, Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = summary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = SrsColors.Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    SrsVectorIcon(
                        icon = SrsIcon.CHEVRON,
                        tint = SrsColors.Soft,
                        modifier = Modifier.size(14.dp),
                        rotated = filterExpanded
                    )
                }
            }

            AnimatedVisibility(visible = filterExpanded) {
                Column(modifier = Modifier.padding(top = 6.dp)) {
                    FilterChipItem(
                        label = "すべて",
                        active = ctrl.filterCategory == "all" && ctrl.filterType == "all",
                        isAll = true,
                        onClick = { ctrl.setFilters("all", "all") }
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "カテゴリ",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = SrsColors.Soft
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ctrl.categories()) { cat ->
                            val selected = ctrl.filterCategory == cat
                            FilterChipItem(
                                label = cat,
                                active = selected,
                                onClick = {
                                    ctrl.setFilters(if (selected) "all" else cat, ctrl.filterType)
                                }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "タイプ",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = SrsColors.Soft
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ctrl.types()) { typ ->
                            val selected = ctrl.filterType == typ
                            FilterChipItem(
                                label = typ,
                                active = selected,
                                onClick = {
                                    ctrl.setFilters(ctrl.filterCategory, if (selected) "all" else typ)
                                }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .background(SrsColors.White)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(ctrl.progressRatio.coerceIn(0f, 1f))
                    .background(SrsColors.Midori)
            )
        }
        HorizontalDivider(thickness = 2.dp, color = SrsColors.Ink)
    }
}

@Composable
private fun CountPill(icon: SrsIcon, count: Int, color: Color) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(SrsColors.White)
            .border(1.5.dp, color, RoundedCornerShape(12.dp))
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SrsVectorIcon(icon, color, Modifier.size(12.dp))
        Spacer(modifier = Modifier.width(3.dp))
        Text(
            text = count.toString(),
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            color = color,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun ToolbarIconButton(
    icon: SrsIcon,
    enabled: Boolean = true,
    borderColor: Color = SrsColors.Ink,
    tintColor: Color = SrsColors.Ink,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val alpha = if (enabled) 1f else 0.35f
    Box(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(SrsColors.White)
            .border(1.8.dp, borderColor.copy(alpha = alpha), RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        SrsVectorIcon(icon, tintColor.copy(alpha = alpha), Modifier.size(17.dp))
    }
}

@Composable
private fun FilterChipItem(
    label: String,
    active: Boolean,
    isAll: Boolean = false,
    onClick: () -> Unit
) {
    val bg = when {
        active && isAll -> SrsColors.Ink
        active -> SrsColors.AiSoft
        else -> SrsColors.White
    }
    val border = when {
        active && isAll -> SrsColors.Ink
        active -> SrsColors.Ai
        else -> SrsColors.Line
    }
    val textColor = when {
        active && isAll -> SrsColors.White
        active -> SrsColors.Ai
        else -> SrsColors.Soft
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(15.dp))
            .background(bg)
            .border(1.5.dp, border, RoundedCornerShape(15.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            color = textColor
        )
    }
}

// ==================== 闪卡主区域 ====================

@Composable
private fun FlashCardStage(
    ctrl: SrsController,
    card: FlashCard,
    speakingTarget: String?,
    onSpeakFront: () -> Unit,
    onSpeakBack: () -> Unit,
    onSpeakExample: () -> Unit,
    onExitCram: () -> Unit,
    onGrade: (Grade) -> Unit
) {
    val schedule = ctrl.stateOf(card)
    val scrollState = rememberScrollState()

    LaunchedEffect(card.key) {
        scrollState.scrollTo(0)
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        shape = RoundedCornerShape(14.dp),
        color = SrsColors.Panel,
        border = BorderStroke(2.dp, SrsColors.Ink),
        shadowElevation = 4.dp
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SrsColors.White)
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MetaTag(card.category.ifBlank { "未分類" }, SrsColors.Ai, SrsColors.White)
                MetaTag(card.type.ifBlank { "カード" }, SrsColors.Soft, SrsColors.White)

                if (ctrl.cramMode) {
                    MetaTag(
                        text = "自由復習(残${ctrl.cramRemaining})",
                        bg = SrsColors.MurasakiSoft,
                        fg = SrsColors.Murasaki,
                        border = SrsColors.Murasaki
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(SrsColors.White)
                            .border(1.5.dp, SrsColors.Murasaki, RoundedCornerShape(10.dp))
                            .clickable(onClick = onExitCram)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text("終了", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = SrsColors.Murasaki)
                    }
                } else {
                    val stateLabel = when (schedule.st) {
                        "new" -> "新規"
                        "lrn" -> "学習中"
                        "relrn" -> "再学習中"
                        else -> String.format(Locale.US, "復習 %d回 / %.2f", schedule.reps, schedule.ease)
                    }
                    MetaTag(stateLabel, SrsColors.White, SrsColors.Soft, SrsColors.Line)
                }
            }
            HorizontalDivider(thickness = 2.dp, color = SrsColors.Ink)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = card.front,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 19.sp,
                        lineHeight = 30.sp,
                        color = SrsColors.Ink,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    SpeakButton(active = speakingTarget == "front", onClick = onSpeakFront)
                }

                if (card.hint.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(13.dp))
                            .background(SrsColors.White)
                            .border(1.5.dp, SrsColors.Line, RoundedCornerShape(13.dp))
                            .clickable { ctrl.hintShown = !ctrl.hintShown }
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SrsVectorIcon(SrsIcon.BULB, SrsColors.Soft, Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("ヒント", fontSize = 12.sp, color = SrsColors.Soft, fontWeight = FontWeight.Bold)
                    }
                    if (ctrl.hintShown) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = card.hint,
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                            color = SrsColors.Soft
                        )
                    }
                }

                if (ctrl.answerShown) {
                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(thickness = 1.5.dp, color = SrsColors.Line)
                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp))
                            .background(SrsColors.AiSoft)
                            .drawBehind {
                                drawRect(
                                    color = SrsColors.Ai,
                                    topLeft = Offset.Zero,
                                    size = Size(5.dp.toPx(), size.height)
                                )
                            }
                            .padding(start = 15.dp, end = 12.dp, top = 11.dp, bottom = 11.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = card.back,
                            fontSize = 16.sp,
                            lineHeight = 27.sp,
                            color = SrsColors.Ink,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        SpeakButton(active = speakingTarget == "back", onClick = onSpeakBack)
                    }

                    if (card.example.isNotBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp))
                                .background(SrsColors.ExampleBg)
                                .border(
                                    1.8.dp,
                                    SrsColors.Ink,
                                    RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp)
                                )
                                .padding(11.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = card.example,
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp,
                                    lineHeight = 24.sp,
                                    color = SrsColors.Ink
                                )
                                if (card.exampleZh.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = card.exampleZh,
                                        fontSize = 13.sp,
                                        lineHeight = 19.sp,
                                        color = SrsColors.Soft
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            SpeakButton(active = speakingTarget == "example", onClick = onSpeakExample)
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 2.dp, color = SrsColors.Ink)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SrsColors.Panel)
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                if (!ctrl.answerShown) {
                    Button(
                        onClick = { ctrl.revealAnswer() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SrsColors.Ink,
                            contentColor = SrsColors.Paper
                        ),
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = PaddingValues(horizontal = 32.dp, vertical = 12.dp)
                    ) {
                        SrsVectorIcon(SrsIcon.EYE, SrsColors.Paper, Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("答えを見る", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    }
                } else {
                    val p = previewIntervals(schedule)
                    val lA = if (ctrl.cramMode) "末尾へ" else formatInterval(p.again)
                    val lH = if (ctrl.cramMode) "記録なし" else formatInterval(p.hard)
                    val lG = if (ctrl.cramMode) "記録なし" else formatInterval(p.good)
                    val lE = if (ctrl.cramMode) "記録なし" else formatInterval(p.easy)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        GradeButton("Again", lA, SrsColors.Shu, Modifier.weight(1f)) { onGrade(Grade.AGAIN) }
                        GradeButton("Hard", lH, SrsColors.Dai, Modifier.weight(1f)) { onGrade(Grade.HARD) }
                        GradeButton("Good", lG, SrsColors.Ai, Modifier.weight(1f)) { onGrade(Grade.GOOD) }
                        GradeButton("Easy", lE, SrsColors.Midori, Modifier.weight(1f)) { onGrade(Grade.EASY) }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetaTag(text: String, bg: Color, fg: Color, border: Color? = null) {
    val mod = Modifier
        .clip(RoundedCornerShape(11.dp))
        .background(bg)
        .let { if (border != null) it.border(1.5.dp, border, RoundedCornerShape(11.dp)) else it }
        .padding(horizontal = 9.dp, vertical = 3.dp)
    Box(modifier = mod) {
        Text(
            text = text,
            fontSize = 11.sp,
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
            .size(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) SrsColors.Ai else SrsColors.White)
            .border(1.8.dp, SrsColors.Ink, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        SrsVectorIcon(SrsIcon.SPEAKER, if (active) SrsColors.White else SrsColors.Ai, Modifier.size(18.dp))
    }
}

@Composable
private fun GradeButton(
    title: String,
    sub: String,
    bg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .border(1.8.dp, SrsColors.Ink, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, color = SrsColors.White, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
        Text(sub, color = SrsColors.White.copy(alpha = 0.92f), fontSize = 11.sp)
    }
}

// ==================== 完成页 / 空筛选提示页 ====================

@Composable
private fun DoneViewStage(
    ctrl: SrsController,
    onResetRequest: () -> Unit
) {
    val list = ctrl.filteredDeck()
    val nowMs = System.currentTimeMillis()
    val upcoming = ctrl.nextUpcomingDue

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = SrsColors.Panel,
        border = BorderStroke(2.dp, SrsColors.Ink),
        shadowElevation = 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (list.isEmpty()) {
                Text(
                    text = "該当するカードがありません",
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 21.sp,
                    color = SrsColors.Ink,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "現在のカテゴリとタイプの組み合わせにはカードが含まれていません。\n別の条件を選ぶか、絞り込みを解除してください。",
                    fontSize = 14.sp,
                    lineHeight = 22.sp,
                    color = SrsColors.Soft,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(18.dp))
                OutlinedButton(
                    onClick = { ctrl.setFilters("all", "all") },
                    border = BorderStroke(1.8.dp, SrsColors.Ink),
                    shape = RoundedCornerShape(9.dp)
                ) {
                    SrsVectorIcon(SrsIcon.LAYERS, SrsColors.Ink, Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("絞り込みを解除", color = SrsColors.Ink, fontWeight = FontWeight.Bold)
                }
            } else {
                val title = when {
                    ctrl.finishedCram -> "自由復習、一周完了!"
                    ctrl.session.reviewed > 0 -> "今日の学習、完了!"
                    else -> "到期のカードはありません"
                }
                Text(
                    text = title,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 22.sp,
                    color = SrsColors.Ink,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = ctrl.quote,
                    fontSize = 13.sp,
                    color = SrsColors.Soft,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))
                val nextText = if (upcoming != null && upcoming > nowMs) {
                    "次回の復習: ${formatInterval(upcoming - nowMs)}後"
                } else {
                    "すべて未学習です"
                }
                Text(
                    text = "今回の学習: ${ctrl.session.reviewed} 枚\n" +
                        "Again ${ctrl.session.again} / Hard ${ctrl.session.hard} / Good ${ctrl.session.good} / Easy ${ctrl.session.easy}\n" +
                        nextText,
                    fontSize = 14.sp,
                    lineHeight = 24.sp,
                    color = SrsColors.Ink,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(20.dp))

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { ctrl.startCramMode() },
                        border = BorderStroke(1.8.dp, SrsColors.Ink),
                        shape = RoundedCornerShape(9.dp)
                    ) {
                        SrsVectorIcon(SrsIcon.ROTATE, SrsColors.Ink, Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("もう一周(自由復習)", color = SrsColors.Ink, fontWeight = FontWeight.Bold)
                    }
                    if (ctrl.filterCategory != "all" || ctrl.filterType != "all") {
                        OutlinedButton(
                            onClick = { ctrl.setFilters("all", "all") },
                            border = BorderStroke(1.8.dp, SrsColors.Ink),
                            shape = RoundedCornerShape(9.dp)
                        ) {
                            SrsVectorIcon(SrsIcon.LAYERS, SrsColors.Ink, Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("絞り込みを解除", color = SrsColors.Ink, fontWeight = FontWeight.Bold)
                        }
                    }
                    OutlinedButton(
                        onClick = onResetRequest,
                        border = BorderStroke(1.8.dp, SrsColors.Shu),
                        shape = RoundedCornerShape(9.dp)
                    ) {
                        SrsVectorIcon(SrsIcon.TRASH, SrsColors.Shu, Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("学習履歴を消去", color = SrsColors.Shu, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// ==================== 帮助与卡组管理弹窗（功能说明） ====================

@Composable
private fun HelpAndDeckDialog(
    ctrl: SrsController,
    onDismiss: () -> Unit,
    onRestoreDefault: () -> Unit,
    onResetDeck: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SrsColors.Panel,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SrsVectorIcon(SrsIcon.INFO, SrsColors.Ai, Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(7.dp))
                Text("使い方・デッキ管理", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "答えを思い出してから「答えを見る」を押し、自己評価で4つのボタンを選びます。次に出る間隔はボタンに表示されます。",
                    fontSize = 13.sp,
                    lineHeight = 20.sp
                )
                Text(
                    text = "• Again: 思い出せない(1分後に再出題)\n" +
                        "• Hard: やっと思い出した\n" +
                        "• Good: 思い出せた(標準)\n" +
                        "• Easy: 楽に思い出せた\n" +
                        "• 完了画面の「もう一周」は進度を汚さない自由復習です。",
                    fontSize = 13.sp,
                    lineHeight = 20.sp
                )
                HorizontalDivider(color = SrsColors.Line)
                Text("上部ボタンの説明(左から)", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(
                    text = "1. 戻る(Undo): 直前の評価を取り消す(最大30手)\n" +
                        "2. 音声設定: 読み上げエンジン・速度・自動再生\n" +
                        "3. Anki 取込(紫・↑): Anki 形式(.txt)を取り込む\n" +
                        "4. Anki 書出(↓): Anki 取込用(.txt)を保存する\n" +
                        "5. CSV 読込: 9列 UTF-8 CSV を読み込む\n" +
                        "6. 使い方(i): この画面・デッキ管理",
                    fontSize = 12.sp,
                    lineHeight = 19.sp,
                    color = SrsColors.Soft
                )
                HorizontalDivider(color = SrsColors.Line)
                Text("デッキ管理", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                    text = "現在: 「${ctrl.deckLabel}」 (${ctrl.deck.size} 枚 / ${if (ctrl.isCustomDeck) "外部読み込み" else "内蔵既定デッキ"})",
                    fontSize = 13.sp,
                    color = SrsColors.Soft
                )
                if (ctrl.isCustomDeck) {
                    OutlinedButton(
                        onClick = onRestoreDefault,
                        border = BorderStroke(1.5.dp, SrsColors.Ink),
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("内蔵の既定デッキに戻す", color = SrsColors.Ink, fontWeight = FontWeight.Bold)
                    }
                }
                OutlinedButton(
                    onClick = onResetDeck,
                    border = BorderStroke(1.5.dp, SrsColors.Shu),
                    shape = RoundedCornerShape(9.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("このデッキの履歴を消去", color = SrsColors.Shu, fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            OutlinedButton(
                onClick = onDismiss,
                border = BorderStroke(1.5.dp, SrsColors.Ink),
                shape = RoundedCornerShape(9.dp)
            ) {
                Text("閉じる", color = SrsColors.Ink, fontWeight = FontWeight.Bold)
            }
        }
    )
}

// ==================== TTS 语音设置弹窗 ====================

@Composable
private fun TtsSettingsDialog(
    ttsManager: AndroidTtsManager,
    prefs: TtsPrefs,
    onEngineSelect: (String) -> Unit,
    onPrefsChange: (TtsPrefs) -> Unit,
    onTestSpeak: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    var engineMenuExpanded by remember { mutableStateOf(false) }
    var voiceMenuExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SrsColors.Panel,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SrsVectorIcon(SrsIcon.SPEAKER, SrsColors.Ink, Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(7.dp))
                Text("読み上げ設定", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(ttsManager.statusText, fontSize = 13.sp, lineHeight = 19.sp, color = SrsColors.Soft)

                if (ttsManager.engines.size > 1) {
                    Text("音声エンジン", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Box {
                        val currentEngine = ttsManager.activeEngineLabel.ifBlank { "端末の既定エンジン" }
                        OutlinedButton(
                            onClick = { engineMenuExpanded = true },
                            border = BorderStroke(1.5.dp, SrsColors.Line),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = currentEngine,
                                color = SrsColors.Ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            SrsVectorIcon(SrsIcon.CHEVRON, SrsColors.Soft, Modifier.size(15.dp))
                        }
                        DropdownMenu(
                            expanded = engineMenuExpanded,
                            onDismissRequest = { engineMenuExpanded = false }
                        ) {
                            ttsManager.engines.forEach { eng ->
                                DropdownMenuItem(
                                    text = { Text(eng.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    onClick = {
                                        engineMenuExpanded = false
                                        onEngineSelect(eng.pkg)
                                    }
                                )
                            }
                        }
                    }
                }

                if (ttsManager.jaVoices.isNotEmpty()) {
                    Text("音声", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Box {
                        val currentLabel = prefs.voiceName.ifBlank { "既定の日本語音声" }
                        OutlinedButton(
                            onClick = { voiceMenuExpanded = true },
                            border = BorderStroke(1.5.dp, SrsColors.Line),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = currentLabel,
                                color = SrsColors.Ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            SrsVectorIcon(SrsIcon.CHEVRON, SrsColors.Soft, Modifier.size(15.dp))
                        }
                        DropdownMenu(
                            expanded = voiceMenuExpanded,
                            onDismissRequest = { voiceMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("既定の日本語音声") },
                                onClick = {
                                    onPrefsChange(prefs.copy(voiceName = ""))
                                    voiceMenuExpanded = false
                                }
                            )
                            ttsManager.jaVoices.forEach { voice ->
                                DropdownMenuItem(
                                    text = { Text(voice.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    onClick = {
                                        onPrefsChange(prefs.copy(voiceName = voice.name))
                                        voiceMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                Text(
                    text = String.format(Locale.US, "速度: %.2f", prefs.rate),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Slider(
                    value = prefs.rate,
                    onValueChange = { value ->
                        val stepped = (value * 20f).roundToInt() / 20f
                        onPrefsChange(prefs.copy(rate = stepped.coerceIn(0.5f, 1.5f)))
                    },
                    valueRange = 0.5f..1.5f,
                    colors = SliderDefaults.colors(
                        thumbColor = SrsColors.Ai,
                        activeTrackColor = SrsColors.Ai
                    )
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable {
                        onPrefsChange(prefs.copy(autoSpeak = !prefs.autoSpeak))
                    }
                ) {
                    Checkbox(
                        checked = prefs.autoSpeak,
                        onCheckedChange = { onPrefsChange(prefs.copy(autoSpeak = it)) },
                        colors = CheckboxDefaults.colors(checkedColor = SrsColors.Ai)
                    )
                    Text("カード表示時に自動で読み上げる", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onTestSpeak,
                        border = BorderStroke(1.5.dp, SrsColors.Ink),
                        shape = RoundedCornerShape(9.dp)
                    ) {
                        SrsVectorIcon(SrsIcon.PLAY, SrsColors.Ink, Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("テスト再生", color = SrsColors.Ink, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onOpenSystemSettings,
                        border = BorderStroke(1.5.dp, SrsColors.Ai),
                        shape = RoundedCornerShape(9.dp)
                    ) {
                        Text("端末 TTS 設定", color = SrsColors.Ai, fontWeight = FontWeight.Bold)
                    }
                }

                Text(
                    text = "日本語音声がない場合は「端末 TTS 設定」から日本語対応エンジン(Google 音声合成・MultiTTS 等)を選択してください。",
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = SrsColors.Soft
                )
            }
        },
        confirmButton = {
            OutlinedButton(
                onClick = onDismiss,
                border = BorderStroke(1.5.dp, SrsColors.Ink),
                shape = RoundedCornerShape(9.dp)
            ) {
                Text("閉じる", color = SrsColors.Ink, fontWeight = FontWeight.Bold)
            }
        }
    )
}

// ==================== 文件读取辅助 ====================

private fun readUriText(context: Context, uri: Uri): String {
    val input = context.contentResolver.openInputStream(uri)
        ?: throw IllegalStateException("Cannot open input stream")
    return BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { it.readText() }
}

private fun getDisplayName(context: Context, uri: Uri): String? {
    return try {
        context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    } catch (_: Exception) {
        null
    }
}
