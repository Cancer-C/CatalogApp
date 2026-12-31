package com.example.avcatalog.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

data class ActressAliasEntry(
    val ja: String,
    val zh: List<String> = emptyList(),
    val en: List<String> = emptyList(),
    val aliases: List<String> = emptyList()
)

data class ResolvedQuery(
    val originalQuery: String,
    val canonicalJapanese: String?,
    val japaneseCandidates: List<String>,
    val englishCandidates: List<String>,
    val allMatchTerms: Set<String>,
    val displayAliases: String,
    val matchedInDictionary: Boolean
)

/**
 * Pure Kotlin CJK script converter (Simplified <-> Traditional <-> Japanese Shinjitai)
 * and Romaji <-> Kana converter for multilingual AV actress search.
 */
object ScriptConverter {

    private val javCodeRegex = Regex("""^(?:[A-Za-z]{2,6}-?\d{2,5}|FC2-?PPV-?\d{4,8})$""", RegexOption.IGNORE_CASE)

    /**
     * Simplified Chinese -> Traditional Chinese (covers surnames, given names, and common catalog characters).
     */
    private val s2tMap: Map<Char, Char> = mapOf(
        '亚' to '亞', '优' to '優', '伦' to '倫', '传' to '傳', '仪' to '儀', '伟' to '偉',
        '关' to '關', '内' to '內', '凤' to '鳳', '刘' to '劉', '剑' to '劍', '勋' to '勳',
        '华' to '華', '协' to '協', '单' to '單', '卫' to '衛', '历' to '歷', '压' to '壓',
        '发' to '發', '台' to '臺', '响' to '響', '圣' to '聖', '国' to '國', '圆' to '圓',
        '声' to '聲', '处' to '處', '梦' to '夢', '奥' to '奧', '娇' to '嬌', '宁' to '寧',
        '宝' to '寶', '实' to '實', '对' to '對', '将' to '將', '尔' to '爾', '尧' to '堯',
        '尽' to '盡', '岚' to '嵐', '岭' to '嶺', '屿' to '嶼', '弥' to '彌', '弯' to '彎',
        '彦' to '彥', '忆' to '憶', '怜' to '憐', '恋' to '戀', '爱' to '愛', '战' to '戰',
        '户' to '戶', '时' to '時', '晓' to '曉', '晖' to '暉', '条' to '條', '杨' to '楊',
        '枫' to '楓', '荣' to '榮', '树' to '樹', '桥' to '橋', '樱' to '櫻', '欢' to '歡',
        '气' to '氣', '汉' to '漢', '汤' to '湯', '泽' to '澤', '浅' to '淺', '润' to '潤',
        '渊' to '淵', '温' to '溫', '满' to '滿', '滨' to '濱', '滩' to '灘', '涩' to '澀',
        '泷' to '瀧', '濑' to '瀨', '灵' to '靈', '灿' to '燦', '犹' to '猶', '独' to '獨',
        '狮' to '獅', '玛' to '瑪', '环' to '環', '现' to '現', '瑶' to '瑤', '电' to '電',
        '画' to '畫', '畅' to '暢', '礼' to '禮', '禅' to '禪', '种' to '種', '筱' to '篠',
        '笕' to '筧', '纪' to '紀', '纯' to '純', '纱' to '紗', '纹' to '紋', '纳' to '納',
        '纸' to '紙', '纷' to '紛', '纺' to '紡', '䌷' to '紬', '细' to '細', '织' to '織',
        '终' to '終', '结' to '結', '绘' to '繪', '绚' to '絢', '络' to '絡', '绝' to '絕',
        '统' to '統', '丝' to '絲', '绢' to '絹', '继' to '繼', '绪' to '緒', '绫' to '綾',
        '续' to '續', '绮' to '綺', '绯' to '緋', '维' to '維', '绵' to '綿', '绿' to '綠',
        '缀' to '綴', '缘' to '緣', '编' to '編', '缠' to '纏', '罗' to '羅', '联' to '聯',
        '胜' to '勝', '艳' to '艷', '艺' to '藝', '节' to '節', '苍' to '蒼', '苏' to '蘇',
        '药' to '藥', '莲' to '蓮', '莹' to '瑩', '萝' to '蘿', '蓝' to '藍', '蔷' to '薔',
        '兰' to '蘭', '叶' to '葉', '双' to '雙', '装' to '裝', '见' to '見', '观' to '觀',
        '诗' to '詩', '诚' to '誠', '语' to '語', '诺' to '諾', '谦' to '謙', '贞' to '貞',
        '贵' to '貴', '贺' to '賀', '资' to '資', '赛' to '賽', '赵' to '趙', '车' to '車',
        '辉' to '輝', '边' to '邊', '达' to '達', '远' to '遠', '连' to '連', '遥' to '遙',
        '钟' to '鐘', '铃' to '鈴', '铭' to '銘', '银' to '銀', '锦' to '錦', '长' to '長',
        '门' to '門', '间' to '間', '阳' to '陽', '陆' to '陸', '陈' to '陳', '雏' to '雛',
        '云' to '雲', '雾' to '霧', '静' to '靜', '韵' to '韻', '须' to '須', '顺' to '順',
        '颖' to '穎', '风' to '風', '飘' to '飄', '飞' to '飛', '饭' to '飯', '马' to '馬',
        '骏' to '駿', '鸟' to '鳥', '鸣' to '鳴', '鸢' to '鳶', '鸥' to '鷗', '鹤' to '鶴',
        '鹰' to '鷹', '鹫' to '鷲', '齐' to '齊', '龙' to '龍', '丽' to '麗', '广' to '廣',
        '岛' to '島', '园' to '園', '东' to '東', '宫' to '宮', '冈' to '岡', '斋' to '齋',
        '凉' to '涼', '咏' to '詠', '儿' to '兒', '码' to '碼', '无' to '無', '丰' to '豐',
        '万' to '萬', '乐' to '樂', '来' to '來', '书' to '書', '与' to '與', '为' to '為',
        '岁' to '歲', '横' to '橫', '枢' to '樞', '设' to '設', '释' to '釋', '粒' to '粒',
        '冲' to '衝', '仓' to '倉', '冢' to '塚', '并' to '並', '绀' to '紺', '红' to '紅',
        '湾' to '灣', '里' to '裡', '满' to '滿', '圣' to '聖', '实' to '實', '凛' to '凜',
        '忧' to '憂', '寻' to '尋', '冈' to '岡', '凤' to '鳳', '鸟' to '鳥', '鹤' to '鶴',
        '聪' to '聰', '洁' to '潔', '乔' to '喬', '亚' to '亞', '买' to '買', '亲' to '親',
        '产' to '產', '从' to '從', '体' to '體', '余' to '餘', '侧' to '側', '侠' to '俠',
        '侦' to '偵', '儿' to '兒', '党' to '黨', '兽' to '獸', '冲' to '沖', '净' to '淨',
        '准' to '準', '几' to '幾', '凯' to '凱', '击' to '擊', '别' to '別', '动' to '動',
        '劲' to '勁', '务' to '務', '劳' to '勞', '势' to '勢', '医' to '醫', '区' to '區',
        '卖' to '賣', '卢' to '盧', '卫' to '衛', '厂' to '廠', '厅' to '廳', '厉' to '厲',
        '参' to '參', '号' to '號', '听' to '聽', '启' to '啟', '吴' to '吳', '员' to '員',
        '咏' to '詠', '图' to '圖', '团' to '團', '园' to '園', '围' to '圍', '场' to '場',
        '坏' to '壞', '声' to '聲', '处' to '處', '备' to '備', '复' to '復', '头' to '頭',
        '夺' to '奪', '奋' to '奮', '妆' to '妝', '妇' to '婦', '妈' to '媽', '孙' to '孫',
        '学' to '學', '审' to '審', '宪' to '憲', '宽' to '寬', '导' to '導', '寿' to '壽',
        '尝' to '嘗', '层' to '層', '属' to '屬', '岁' to '歲', '岛' to '島', '峡' to '峽',
        '峰' to '峰', '川' to '川', '师' to '師', '帅' to '帥', '带' to '帶', '帮' to '幫',
        '广' to '廣', '庄' to '莊', '庆' to '慶', '库' to '庫', '应' to '應', '张' to '張',
        '强' to '強', '归' to '歸', '录' to '錄', '彩' to '彩', '彻' to '徹', '征' to '徵',
        '怀' to '懷', '态' to '態', '总' to '總', '恶' to '惡', '惊' to '驚', '惨' to '慘',
        '惯' to '慣', '戏' to '戲', '户' to '戶', '执' to '執', '扩' to '擴', '扫' to '掃',
        '扬' to '揚', '护' to '護', '报' to '報', '拟' to '擬', '拥' to '擁', '择' to '擇',
        '换' to '換', '据' to '據', '摄' to '攝', '数' to '數', '断' to '斷', '无' to '無',
        '旧' to '舊', '昼' to '晝', '显' to '顯', '晋' to '晉', '晚' to '晚', '术' to '術',
        '机' to '機', '杀' to '殺', '杂' to '雜', '权' to '權', '极' to '極', '构' to '構',
        '标' to '標', '栋' to '棟', '栏' to '欄', '样' to '樣', '档' to '檔', '检' to '檢',
        '横' to '橫', '欢' to '歡', '欧' to '歐', '岁' to '歲', '历' to '歷', '残' to '殘',
        '毕' to '畢', '沟' to '溝', '没' to '沒', '沪' to '滬', '河' to '河', '洁' to '潔',
        '济' to '濟', '浓' to '濃', '测' to '測', '浆' to '漿', '游' to '遊', '溪' to '溪',
        '灯' to '燈', '灰' to '灰', '点' to '點', '炼' to '煉', '热' to '熱', '烧' to '燒',
        '爱' to '愛', '爷' to '爺', '牵' to '牽', '犹' to '猶', '状' to '狀', '狭' to '狹',
        '猎' to '獵', '猫' to '貓', '献' to '獻', '环' to '環', '现' to '現', '玺' to '璽',
        '电' to '電', '画' to '畫', '畅' to '暢', '疗' to '療', '疯' to '瘋', '症' to '症',
        '发' to '發', '皱' to '皺', '盐' to '鹽', '监' to '監', '盖' to '蓋', '盘' to '盤',
        '众' to '眾', '睁' to '睜', '矫' to '矯', '硕' to '碩', '确' to '確', '码' to '碼',
        '礼' to '禮', '祯' to '禎', '离' to '離', '秀' to '秀', '秋' to '秋', '种' to '種',
        '积' to '積', '称' to '稱', '稳' to '穩', '穷' to '窮', '竞' to '競', '笔' to '筆',
        '笼' to '籠', '筑' to '築', '简' to '簡', '筹' to '籌', '类' to '類', '粮' to '糧',
        '系' to '系', '约' to '約', '红' to '紅', '级' to '級', '纵' to '縱', '线' to '線',
        '练' to '練', '组' to '組', '经' to '經', '给' to '給', '绩' to '績', '缓' to '緩',
        '网' to '網', '罗' to '羅', '罚' to '罰', '罢' to '罷', '翘' to '翹', '闻' to '聞',
        '职' to '職', '聪' to '聰', '肃' to '肅', '肤' to '膚', '胜' to '勝', '胶' to '膠',
        '脉' to '脈', '脏' to '臟', '脑' to '腦', '脱' to '脫', '脸' to '臉', '腊' to '臘',
        '临' to '臨', '举' to '舉', '兴' to '興', '舍' to '舍', '舰' to '艦', '艰' to '艱',
        '节' to '節', '芦' to '蘆', '芬' to '芬', '苍' to '蒼', '苏' to '蘇', '范' to '范',
        '茎' to '莖', '茧' to '繭', '荐' to '薦', '荡' to '蕩', '荣' to '榮', '荧' to '熒',
        '药' to '藥', '莱' to '萊', '莲' to '蓮', '获' to '獲', '莹' to '瑩', '营' to '營',
        '萧' to '蕭', '萨' to '薩', '落' to '落', '著' to '著', '葛' to '葛', '董' to '董',
        '蒋' to '蔣', '蒙' to '蒙', '蓝' to '藍', '藏' to '藏', '藤' to '藤', '兰' to '蘭',
        '虑' to '慮', '虫' to '蟲', '虽' to '雖', '虾' to '蝦', '蚀' to '蝕', '蛮' to '蠻',
        '卫' to '衛', '补' to '補', '表' to '表', '衬' to '襯', '衰' to '衰', '装' to '裝',
        '裤' to '褲', '西' to '西', '要' to '要', '见' to '見', '观' to '觀', '规' to '規',
        '视' to '視', '览' to '覽', '觉' to '覺', '触' to '觸', '订' to '訂', '计' to '計',
        '认' to '認', '讨' to '討', '让' to '讓', '训' to '訓', '议' to '議', '记' to '記',
        '讲' to '講', '许' to '許', '论' to '論', '设' to '設', '访' to '訪', '证' to '證',
        '评' to '評', '识' to '識', '诉' to '訴', '词' to '詞', '译' to '譯', '试' to '試',
        '话' to '話', '诞' to '誕', '询' to '詢', '该' to '該', '详' to '詳', '语' to '語',
        '误' to '誤', '说' to '說', '请' to '請', '诸' to '諸', '读' to '讀', '课' to '課',
        '谁' to '誰', '调' to '調', '谈' to '談', '谋' to '謀', '谜' to '謎', '谢' to '謝',
        '谨' to '謹', '谱' to '譜', '贝' to '貝', '负' to '負', '财' to '財', '贡' to '貢',
        '贫' to '貧', '货' to '貨', '贪' to '貪', '贯' to '貫', '责' to '責', '贤' to '賢',
        '败' to '敗', '账' to '賬', '质' to '質', '购' to '購', '贴' to '貼', '贵' to '貴',
        '贷' to '貸', '贸' to '貿', '费' to '費', '贺' to '賀', '贼' to '賊', '贾' to '賈',
        '资' to '資', '赏' to '賞', '赖' to '賴', '赚' to '賺', '赛' to '賽', '赞' to '讚',
        '赠' to '贈', '赢' to '贏', '赶' to '趕', '起' to '起', '趁' to '趁', '超' to '超',
        '越' to '越', '趋' to '趨', '跃' to '躍', '踪' to '蹤', '身' to '身', '躯' to '軀',
        '车' to '車', '轨' to '軌', '轩' to '軒', '转' to '轉', '轮' to '輪', '软' to '軟',
        '轰' to '轟', '轻' to '輕', '载' to '載', '较' to '較', '辅' to '輔', '辆' to '輛',
        '辈' to '輩', '辉' to '輝', '辑' to '輯', '输' to '輸', '辞' to '辭', '辩' to '辯',
        '边' to '邊', '辽' to '遼', '达' to '達', '迁' to '遷', '过' to '過', '迈' to '邁',
        '运' to '運', '近' to '近', '返' to '返', '还' to '還', '这' to '這', '进' to '進',
        '远' to '遠', '违' to '違', '连' to '連', '迟' to '遲', '迹' to '跡', '选' to '選',
        '逊' to '遜', '递' to '遞', '逻' to '邏', '遗' to '遺', '遥' to '遙', '邓' to '鄧',
        '郑' to '鄭', '邻' to '鄰', '郁' to '鬱', '郊' to '郊', '郎' to '郎', '部' to '部',
        '郭' to '郭', '都' to '都', '酱' to '醬', '采' to '采', '释' to '釋', '里' to '里',
        '重' to '重', '野' to '野', '量' to '量', '金' to '金', '针' to '針', '钓' to '釣',
        '钗' to '釵', '钟' to '鐘', '钢' to '鋼', '钦' to '欽', '钧' to '鈞', '铃' to '鈴',
        '铁' to '鐵', '铂' to '鉑', '钻' to '鑽', '铭' to '銘', '银' to '銀', '销' to '銷',
        '锁' to '鎖', '锋' to '鋒', '错' to '錯', '锦' to '錦', '锡' to '錫', '镇' to '鎮',
        '镜' to '鏡', '长' to '長', '门' to '門', '闪' to '閃', '闭' to '閉', '问' to '問',
        '闯' to '闖', '闻' to '聞', '间' to '間', '闷' to '悶', '闹' to '鬧', '闺' to '閨',
        '阁' to '閣', '阅' to '閱', '队' to '隊', '防' to '防', '阳' to '陽', '阴' to '陰',
        '阵' to '陣', '阶' to '階', '际' to '際', '陆' to '陸', '陈' to '陳', '降' to '降',
        '险' to '險', '陪' to '陪', '隐' to '隱', '难' to '難', '雏' to '雛', '雕' to '雕',
        '雨' to '雨', '雪' to '雪', '云' to '雲', '零' to '零', '雷' to '雷', '雾' to '霧',
        '震' to '震', '露' to '露', '霸' to '霸', '青' to '青', '静' to '靜', '非' to '非',
        '面' to '面', '韩' to '韓', '音' to '音', '韵' to '韻', '响' to '響', '页' to '頁',
        '顶' to '頂', '项' to '項', '顺' to '順', '须' to '須', '顽' to '頑', '顾' to '顧',
        '顿' to '頓', '颁' to '頒', '颂' to '頌', '预' to '預', '领' to '領', '颇' to '頗',
        '频' to '頻', '颗' to '顆', '题' to '題', '颜' to '顏', '额' to '額', '颠' to '顛',
        '颤' to '顫', '风' to '風', '飘' to '飄', '飞' to '飛', '食' to '食', '饭' to '飯',
        '饮' to '飲', '饰' to '飾', '饱' to '飽', '饲' to '飼', '饼' to '餅', '馆' to '館',
        '首' to '首', '香' to '香', '马' to '馬', '驭' to '馭', '驰' to '馳', '驱' to '驅',
        '驳' to '駁', '驻' to '駐', '驼' to '駝', '驾' to '駕', '骂' to '罵', '骄' to '驕',
        '骆' to '駱', '验' to '驗', '骏' to '駿', '骑' to '騎', '骗' to '騙', '骚' to '騷',
        '骤' to '驟', '骨' to '骨', '高' to '高', '鬓' to '鬢', '斗' to '鬥', '鬼' to '鬼',
        '魂' to '魂', '魅' to '魅', '魔' to '魔', '鱼' to '魚', '鲁' to '魯', '鲜' to '鮮',
        '鲸' to '鯨', '鸟' to '鳥', '鸡' to '雞', '鸣' to '鳴', '鸥' to '鷗', '鸦' to '鴉',
        '鸭' to '鴨', '鸿' to '鴻', '鹅' to '鵝', '鹊' to '鵲', '鹏' to '鵬', '鹤' to '鶴',
        '鹰' to '鷹', '鹫' to '鷲', '鹿' to '鹿', '麦' to '麥', '麻' to '麻', '黄' to '黃',
        '黎' to '黎', '黑' to '黑', '默' to '默', '齐' to '齊', '齿' to '齒', '龄' to '齡',
        '龙' to '龍', '龟' to '龜'
    )

    /**
     * Traditional Chinese -> Japanese Shinjitai Kanji overrides (where JP differs from Traditional Chinese).
     */
    private val t2jpOverrides: Map<Char, Char> = mapOf(
        '櫻' to '桜', '澤' to '沢', '廣' to '広', '亞' to '亜', '繪' to '絵',
        '步' to '歩', '黑' to '黒', '惠' to '恵', '實' to '実', '榮' to '栄',
        '齋' to '斎', '濱' to '浜', '瀧' to '滝', '瀨' to '瀬', '戶' to '戸',
        '遙' to '遥', '穗' to '穂', '條' to '条', '淺' to '浅', '雙' to '双',
        '戀' to '恋', '邊' to '辺', '淵' to '渕', '澀' to '渋', '澁' to '渋',
        '綠' to '緑', '樂' to '楽', '來' to '来', '傳' to '伝', '關' to '関',
        '國' to '国', '圓' to '円', '聲' to '声', '寶' to '宝', '對' to '対',
        '彌' to '弥', '德' to '徳', '曉' to '暁', '歡' to '歓', '氣' to '気',
        '滿' to '満', '靈' to '霊', '禮' to '礼', '稻' to '稲', '絲' to '糸',
        '繼' to '継', '續' to '続', '緣' to '縁', '艷' to '艶', '藝' to '芸',
        '螢' to '蛍', '瑩' to '蛍', '觀' to '観', '靜' to '静', '齊' to '斉',
        '龍' to '竜', '豐' to '豊', '萬' to '万', '眞' to '真', '黃' to '黄',
        '靑' to '青', '溫' to '温', '內' to '内', '奧' to '奥', '凜' to '凛',
        '劍' to '剣', '勳' to '勲', '單' to '単', '歷' to '歴', '壓' to '圧',
        '發' to '発', '臺' to '台', '處' to '処', '將' to '将', '盡' to '尽',
        '灣' to '湾', '戰' to '戦', '獨' to '独', '畫' to '画', '禪' to '禅',
        '絕' to '絶', '藥' to '薬', '裝' to '装', '點' to '点', '熱' to '熱',
        '圖' to '図', '團' to '団', '應' to '応', '歸' to '帰', '總' to '総',
        '惡' to '悪', '戲' to '戯', '數' to '数', '斷' to '断', '舊' to '旧',
        '晝' to '昼', '顯' to '顕', '權' to '権', '樣' to '様', '檢' to '検',
        '橫' to '横', '歐' to '欧', '殘' to '残', '濟' to '済', '燈' to '灯',
        '燒' to '焼', '狀' to '状', '狹' to '狭', '獵' to '猟', '獻' to '献',
        '鹽' to '塩', '蓋' to '蓋', '稱' to '称', '穩' to '穏', '絲' to '糸',
        '經' to '経', '績' to '績', '聰' to '聡', '肅' to '粛', '腦' to '脳',
        '舉' to '挙', '興' to '興', '舍' to '舎', '蟲' to '虫', '雖' to '雖',
        '觸' to '触', '譯' to '訳', '讀' to '読', '證' to '証', '賣' to '売',
        '贊' to '賛', '轉' to '転', '輕' to '軽', '辭' to '辞', '辯' to '弁',
        '遲' to '遅', '遞' to '逓', '釋' to '釈', '鐵' to '鉄', '鑄' to '鋳',
        '錢' to '銭', '鎮' to '鎮', '險' to '険', '隱' to '隠', '雜' to '雑',
        '顏' to '顔', '顯' to '顕', '驅' to '駆', '驗' to '験', '騷' to '騒',
        '髮' to '髪', '鬪' to '闘', '鷄' to '鶏', '麥' to '麦', '齒' to '歯',
        '齡' to '齢', '龜' to '亀', '兒' to '児', '與' to '与', '為' to '為',
        '歲' to '歳', '從' to '従', '體' to '体', '餘' to '余', '黨' to '党',
        '獸' to '獣', '淨' to '浄', '醫' to '医', '區' to '区', '廳' to '庁',
        '勵' to '励', '參' to '参', '號' to '号', '聽' to '聴', '團' to '団',
        '圍' to '囲', '壞' to '壊', '學' to '学', '寬' to '寛', '壽' to '寿',
        '層' to '層', '屬' to '属', '峽' to '峡', '帶' to '帯', '莊' to '荘',
        '慶' to '慶', '錄' to '録', '懷' to '懐', '慘' to '惨', '擴' to '拡',
        '掃' to '掃', '攝' to '摂', '雜' to '雑', '歲' to '歳', '涉' to '渉',
        '沖' to '沖', '衝' to '衝', '瑤' to '瑶', '裡' to '里', '裡' to '里'
    )

    private val jpToTradMap: Map<Char, Char> = buildMap {
        for ((t, jp) in t2jpOverrides) {
            if (jp != t && !containsKey(jp)) put(jp, t)
        }
    }

    /**
     * Reverse map: Traditional Chinese & Japanese Shinjitai -> Simplified Chinese (canonical folded form).
     */
    private val foldCharMap: Map<Char, Char> = buildMap {
        // First map Traditional -> Simplified
        for ((s, t) in s2tMap) {
            if (!containsKey(t)) put(t, s)
        }
        // Then map Japanese Shinjitai -> Simplified (via Traditional if applicable)
        for ((t, jp) in t2jpOverrides) {
            val simp = get(t) ?: t
            if (!containsKey(jp)) put(jp, simp)
        }
        // Extra explicit JP -> Simplified folds
        put('桜', '樱')
        put('沢', '泽')
        put('広', '广')
        put('亜', '亚')
        put('絵', '绘')
        put('歩', '步')
        put('黒', '黑')
        put('恵', '惠')
        put('実', '实')
        put('栄', '荣')
        put('斎', '斋')
        put('浜', '滨')
        put('滝', '泷')
        put('瀬', '濑')
        put('戸', '户')
        put('遥', '遥')
        put('遙', '遥')
        put('穂', '穗')
        put('条', '条')
        put('條', '条')
        put('浅', '浅')
        put('淺', '浅')
        put('双', '双')
        put('雙', '双')
        put('恋', '恋')
        put('戀', '恋')
        put('辺', '边')
        put('邊', '边')
        put('渕', '渊')
        put('淵', '渊')
        put('渋', '涩')
        put('澁', '涩')
        put('澀', '涩')
        put('緑', '绿')
        put('楽', '乐')
        put('来', '来')
        put('來', '来')
        put('凛', '凛')
        put('凜', '凛')
        put('紬', '紬')
        put('䌷', '紬')
        put('々', '々')
    }

    /**
     * Converts Simplified Chinese or Japanese Shinjitai into Traditional Chinese.
     */
    fun toTraditionalChinese(input: String): String {
        if (input.isEmpty()) return input
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val mapped = s2tMap[ch] ?: jpToTradMap[ch] ?: ch
            sb.append(mapped)
        }
        return sb.toString()
    }

    /**
     * Converts Simplified or Traditional Chinese into Japanese Shinjitai Kanji.
     */
    fun toJapaneseKanji(input: String): String {
        if (input.isEmpty()) return input
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val trad = s2tMap[ch] ?: ch
            val jp = t2jpOverrides[trad] ?: trad
            sb.append(jp)
        }
        return sb.toString()
    }

    /**
     * Normalizes a string into a canonical match key:
     * - lowercased
     * - strips spaces, dashes, dots, middle dots, quotes, parentheses
     * - folds Traditional Chinese & Japanese Shinjitai -> Simplified Chinese
     * - folds Katakana -> Hiragana so カレン and かれん match equally
     */
    fun foldForMatch(input: String): String {
        if (input.isEmpty()) return ""
        val sb = StringBuilder(input.length)
        for (ch in input.lowercase()) {
            when {
                ch.isWhitespace() || ch in charArrayOf('-', '_', '·', '・', '.', '\'', '’', '(', ')', '（', '）', '/', '\\', ',') -> continue
                ch in '\u30A1'..'\u30F6' -> sb.append((ch.code - 0x60).toChar()) // Katakana -> Hiragana
                else -> sb.append(foldCharMap[ch] ?: ch)
            }
        }
        return sb.toString()
    }

    /**
     * Simplifies Romaji long vowel spellings ("ou"->"o", "uu"->"u", "oo"->"o") for loose matching.
     */
    fun simplifyRomaji(input: String): String {
        return input.lowercase()
            .replace("ou", "o")
            .replace("oo", "o")
            .replace("uu", "u")
            .replace("oh", "o")
    }

    fun isJavCode(input: String): Boolean = javCodeRegex.matches(input.trim())

    fun containsCjk(input: String): Boolean = input.any { ch ->
        ch in '\u4E00'..'\u9FFF' || ch in '\u3400'..'\u4DBF'
    }

    fun containsKana(input: String): Boolean = input.any { ch ->
        ch in '\u3040'..'\u309F' || ch in '\u30A0'..'\u30FF'
    }

    fun isLatinName(input: String): Boolean {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return false
        var hasLetter = false
        for (ch in trimmed) {
            if (ch in 'a'..'z' || ch in 'A'..'Z') {
                hasLetter = true
            } else if (!ch.isWhitespace() && ch !in charArrayOf('-', '.', '\'', '’')) {
                return false
            }
        }
        return hasLetter
    }

    fun swapTwoWordOrder(input: String): String? {
        val parts = input.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (parts.size != 2) return null
        return "${parts[1]} ${parts[0]}"
    }

    private val romajiTable: List<Pair<String, String>> = listOf(
        // 3-char digraphs
        "sha" to "しゃ", "shi" to "し", "shu" to "しゅ", "sho" to "しょ",
        "cha" to "ちゃ", "chi" to "ち", "chu" to "ちゅ", "cho" to "ちょ",
        "tsu" to "つ",
        "kya" to "きゃ", "kyu" to "きゅ", "kyo" to "きょ",
        "nya" to "にゃ", "nyu" to "にゅ", "nyo" to "にょ",
        "hya" to "ひゃ", "hyu" to "ひゅ", "hyo" to "ひょ",
        "mya" to "みゃ", "myu" to "みゅ", "myo" to "みょ",
        "rya" to "りゃ", "ryu" to "りゅ", "ryo" to "りょ",
        "gya" to "ぎゃ", "gyu" to "ぎゅ", "gyo" to "ぎょ",
        "bya" to "びゃ", "byu" to "びゅ", "byo" to "びょ",
        "pya" to "ぴゃ", "pyu" to "ぴゅ", "pyo" to "ぴょ",
        "jya" to "じゃ", "jyu" to "じゅ", "jyo" to "じょ",
        // 2-char syllables
        "ka" to "か", "ki" to "き", "ku" to "く", "ke" to "け", "ko" to "こ",
        "sa" to "さ", "si" to "し", "su" to "す", "se" to "せ", "so" to "そ",
        "ta" to "た", "ti" to "ち", "tu" to "つ", "te" to "て", "to" to "と",
        "na" to "な", "ni" to "に", "nu" to "ぬ", "ne" to "ね", "no" to "の",
        "ha" to "は", "hi" to "ひ", "fu" to "ふ", "hu" to "ふ", "he" to "へ", "ho" to "ほ",
        "ma" to "ま", "mi" to "み", "mu" to "む", "me" to "め", "mo" to "も",
        "ya" to "や", "yu" to "ゆ", "yo" to "よ",
        "ra" to "ら", "ri" to "り", "ru" to "る", "re" to "れ", "ro" to "ろ",
        "la" to "ら", "li" to "り", "lu" to "る", "le" to "れ", "lo" to "ろ",
        "wa" to "わ", "wi" to "うぃ", "we" to "うぇ", "wo" to "を",
        "ga" to "が", "gi" to "ぎ", "gu" to "ぐ", "ge" to "げ", "go" to "ご",
        "za" to "ざ", "ji" to "じ", "zi" to "じ", "zu" to "ず", "ze" to "ぜ", "zo" to "ぞ",
        "da" to "だ", "di" to "ぢ", "du" to "づ", "de" to "で", "do" to "ど",
        "ba" to "ば", "bi" to "び", "bu" to "ぶ", "be" to "べ", "bo" to "ぼ",
        "pa" to "ぱ", "pi" to "ぴ", "pu" to "ぷ", "pe" to "ぺ", "po" to "ぽ",
        "ja" to "じゃ", "ju" to "じゅ", "jo" to "じょ",
        "fa" to "ふぁ", "fi" to "ふぃ", "fe" to "ふぇ", "fo" to "ふぉ",
        "va" to "ゔぁ", "vi" to "ゔぃ", "vu" to "ゔ", "ve" to "ゔぇ", "vo" to "ゔぉ",
        // 1-char vowels
        "a" to "あ", "i" to "い", "u" to "う", "e" to "え", "o" to "お"
    )

    /**
     * Best-effort Hepburn/Kunrei Romaji to Hiragana conversion.
     * Returns null if input contains unconvertible characters or is not valid Romaji.
     */
    fun romajiToHiragana(input: String): String? {
        val clean = input.trim().lowercase().replace(Regex("[\\s\\-']+"), "")
        if (clean.length < 2 || !clean.all { it in 'a'..'z' }) return null

        val sb = StringBuilder()
        var i = 0
        while (i < clean.length) {
            val ch = clean[i]
            // Double consonant -> small tsu (except nn)
            if (i + 1 < clean.length && ch == clean[i + 1] && ch !in "aeioun") {
                sb.append('っ')
                i++
                continue
            }
            // 'n' before non-vowel (or at end of word) -> ん
            if (ch == 'n') {
                val next = clean.getOrNull(i + 1)
                if (next == null || (next !in "aeiouy" && next != 'n')) {
                    sb.append('ん')
                    i++
                    continue
                }
                val afterNext = clean.getOrNull(i + 2)
                if (next == 'n' && (afterNext == null || afterNext !in "aeiouy")) {
                    sb.append('ん')
                    i += 2
                    continue
                }
            }
            // 'm' before b/p/m -> ん (e.g. "shimbun", "unpai"/"umpai")
            if (ch == 'm') {
                val next = clean.getOrNull(i + 1)
                if (next == 'b' || next == 'p') {
                    sb.append('ん')
                    i++
                    continue
                }
            }

            var matched = false
            for ((rom, kana) in romajiTable) {
                if (clean.startsWith(rom, startIndex = i)) {
                    sb.append(kana)
                    i += rom.length
                    matched = true
                    break
                }
            }
            if (!matched) return null
        }
        return sb.toString().takeIf { it.isNotEmpty() }
    }

    fun hiraganaToKatakana(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            if (ch in '\u3041'..'\u3096') {
                sb.append((ch.code + 0x60).toChar())
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }
}

/**
 * Core pure-Kotlin multilingual alias engine (easily unit-testable on JVM).
 */
class ActressNameEngine(
    initialEntries: List<ActressAliasEntry> = emptyList(),
    private val onPersistDynamic: ((Map<String, Set<String>>) -> Unit)? = null
) {
    private val entries = mutableListOf<ActressAliasEntry>()
    private val exactIndex = HashMap<String, MutableList<ActressAliasEntry>>()
    private val simplifiedRomajiIndex = HashMap<String, MutableList<ActressAliasEntry>>()
    private val dynamicGroups = ConcurrentHashMap<String, MutableSet<String>>()

    private val categoryAliases = mapOf(
        "中字" to listOf("字幕", "中字", "chinese"),
        "字幕" to listOf("字幕", "中字", "chinese"),
        "中文字幕" to listOf("字幕", "中字", "chinese"),
        "无码" to listOf("无码", "無碼", "uncensored", "heyzo", "smbd", "smd", "cwp", "skyhd"),
        "步兵" to listOf("无码", "無碼", "uncensored", "heyzo", "smbd", "smd"),
        "有码" to listOf("有码", "有碼", "字幕", "vr"),
        "骑兵" to listOf("有码", "有碼", "字幕", "vr"),
        "巨乳" to listOf("巨乳", "爆乳", "超乳"),
        "大奶" to listOf("巨乳", "爆乳", "超乳"),
        "爆乳" to listOf("巨乳", "爆乳", "超乳")
    )

    init {
        initialEntries.forEach { addEntryInternal(it) }
    }

    @Synchronized
    fun loadDynamicAliases(saved: Map<String, Set<String>>) {
        for ((k, group) in saved) {
            if (k.isNotBlank() && group.isNotEmpty()) {
                dynamicGroups.computeIfAbsent(k) { LinkedHashSet() }.addAll(group)
            }
        }
    }

    @Synchronized
    private fun addEntryInternal(entry: ActressAliasEntry) {
        entries += entry
        val allNames = buildList {
            add(entry.ja)
            addAll(entry.zh)
            addAll(entry.en)
            addAll(entry.aliases)
        }
        for (raw in allNames) {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) continue
            indexTerm(trimmed, entry)
            // For 2-word English/Romaji names, automatically index reversed word order too
            if (ScriptConverter.isLatinName(trimmed)) {
                ScriptConverter.swapTwoWordOrder(trimmed)?.let { swapped ->
                    indexTerm(swapped, entry)
                }
            }
        }
    }

    private fun indexTerm(term: String, entry: ActressAliasEntry) {
        val folded = ScriptConverter.foldForMatch(term)
        if (folded.isNotEmpty()) {
            val bucket = exactIndex.getOrPut(folded) { mutableListOf() }
            if (entry !in bucket) bucket += entry
        }
        if (ScriptConverter.isLatinName(term)) {
            val simp = ScriptConverter.foldForMatch(ScriptConverter.simplifyRomaji(term))
            if (simp.isNotEmpty()) {
                val bucket = simplifiedRomajiIndex.getOrPut(simp) { mutableListOf() }
                if (entry !in bucket) bucket += entry
            }
        }
    }

    /**
     * Remembers a runtime-discovered equivalence between names (e.g., Chinese/English <-> Japanese).
     */
    fun rememberAlias(vararg rawNames: String) {
        val clean = rawNames.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (clean.size < 2) return

        val keys = buildSet {
            for (name in clean) {
                val folded = ScriptConverter.foldForMatch(name)
                if (folded.isNotEmpty()) add(folded)
                if (ScriptConverter.isLatinName(name)) {
                    ScriptConverter.swapTwoWordOrder(name)?.let { swapped ->
                        val sf = ScriptConverter.foldForMatch(swapped)
                        if (sf.isNotEmpty()) add(sf)
                    }
                    val simp = ScriptConverter.foldForMatch(ScriptConverter.simplifyRomaji(name))
                    if (simp.isNotEmpty()) add(simp)
                }
            }
        }

        // Merge with any existing groups
        val mergedValues = LinkedHashSet<String>()
        mergedValues.addAll(clean)
        for (k in keys) {
            dynamicGroups[k]?.let { mergedValues.addAll(it) }
        }
        for (k in keys) {
            dynamicGroups[k] = LinkedHashSet(mergedValues)
        }
        onPersistDynamic?.invoke(dynamicGroups.mapValues { it.value.toSet() })
    }

    /**
     * Synchronously resolves a query using the built-in dictionary, dynamic cache,
     * CJK script conversion, word-order swapping, and Romaji->Kana fallback.
     */
    fun resolveLocal(rawQuery: String): ResolvedQuery {
        val q = rawQuery.trim()
        if (q.isEmpty()) {
            return ResolvedQuery(
                originalQuery = "",
                canonicalJapanese = null,
                japaneseCandidates = emptyList(),
                englishCandidates = emptyList(),
                allMatchTerms = emptySet(),
                displayAliases = "",
                matchedInDictionary = false
            )
        }

        val foldedQ = ScriptConverter.foldForMatch(q)
        val matchedEntries = LinkedHashSet<ActressAliasEntry>()

        // 1. Exact folded match
        exactIndex[foldedQ]?.let { matchedEntries.addAll(it) }

        // 2. Simplified Romaji match (e.g. "Mayuki Itou" -> "Mayuki Ito", "Miku Oohashi" -> "Miku Ohashi")
        if (matchedEntries.isEmpty() && ScriptConverter.isLatinName(q)) {
            val simp = ScriptConverter.foldForMatch(ScriptConverter.simplifyRomaji(q))
            simplifiedRomajiIndex[simp]?.let { matchedEntries.addAll(it) }
            ScriptConverter.swapTwoWordOrder(q)?.let { swapped ->
                val swappedFolded = ScriptConverter.foldForMatch(swapped)
                exactIndex[swappedFolded]?.let { matchedEntries.addAll(it) }
                val swappedSimp = ScriptConverter.foldForMatch(ScriptConverter.simplifyRomaji(swapped))
                simplifiedRomajiIndex[swappedSimp]?.let { matchedEntries.addAll(it) }
            }
        }

        // 3. Prefix / substring match for partial queries (e.g., "樱空", "hatano", "kawakita", "mikami")
        val partialEntries = LinkedHashSet<ActressAliasEntry>()
        if (matchedEntries.isEmpty() && foldedQ.length >= 2 && !ScriptConverter.isJavCode(q)) {
            val isLatin = ScriptConverter.isLatinName(q)
            val minLen = if (isLatin) 4 else 2
            if (foldedQ.length >= minLen) {
                for ((key, list) in exactIndex) {
                    if (key.contains(foldedQ)) {
                        partialEntries.addAll(list)
                        if (partialEntries.size >= 8) break
                    }
                }
            }
        }

        // 4. Dynamic runtime aliases
        val dynamicNames = LinkedHashSet<String>()
        dynamicGroups[foldedQ]?.let { dynamicNames.addAll(it) }
        if (ScriptConverter.isLatinName(q)) {
            ScriptConverter.swapTwoWordOrder(q)?.let { swapped ->
                dynamicGroups[ScriptConverter.foldForMatch(swapped)]?.let { dynamicNames.addAll(it) }
            }
            val simp = ScriptConverter.foldForMatch(ScriptConverter.simplifyRomaji(q))
            dynamicGroups[simp]?.let { dynamicNames.addAll(it) }
        }

        val activeEntries = if (matchedEntries.isNotEmpty()) matchedEntries else partialEntries
        val hasExactMatch = matchedEntries.isNotEmpty() || dynamicNames.isNotEmpty()

        val jpCandidates = LinkedHashSet<String>()
        val enCandidates = LinkedHashSet<String>()
        val allTerms = LinkedHashSet<String>()

        fun addMatchTerm(t: String) {
            val f = ScriptConverter.foldForMatch(t)
            if (f.isNotEmpty()) allTerms += f
            val rawLower = t.trim().lowercase()
            if (rawLower.isNotEmpty()) allTerms += rawLower
        }

        addMatchTerm(q)
        categoryAliases[q]?.forEach { addMatchTerm(it) }
        categoryAliases[q.lowercase()]?.forEach { addMatchTerm(it) }

        // Add entries from dictionary
        for (entry in activeEntries) {
            jpCandidates += entry.ja
            addMatchTerm(entry.ja)
            for (alias in entry.aliases) {
                if (ScriptConverter.containsCjk(alias) || ScriptConverter.containsKana(alias)) {
                    jpCandidates += alias
                } else if (ScriptConverter.isLatinName(alias)) {
                    enCandidates += alias
                }
                addMatchTerm(alias)
            }
            for (zh in entry.zh) {
                addMatchTerm(zh)
            }
            for (en in entry.en) {
                enCandidates += en
                addMatchTerm(en)
                ScriptConverter.swapTwoWordOrder(en)?.let { swapped ->
                    enCandidates += swapped
                    addMatchTerm(swapped)
                }
            }
        }

        // Add dynamic cached aliases
        for (dyn in dynamicNames) {
            addMatchTerm(dyn)
            if (ScriptConverter.containsKana(dyn) || ScriptConverter.containsCjk(dyn)) {
                jpCandidates += dyn
            }
            if (ScriptConverter.isLatinName(dyn)) {
                enCandidates += dyn
                ScriptConverter.swapTwoWordOrder(dyn)?.let { enCandidates += it }
            }
        }

        // Add script conversion fallbacks for CJK queries (covers ALL Kanji actresses!)
        if (ScriptConverter.containsCjk(q)) {
            val jpKanji = ScriptConverter.toJapaneseKanji(q)
            val trad = ScriptConverter.toTraditionalChinese(q)
            if (jpKanji.isNotBlank()) {
                jpCandidates += jpKanji
                addMatchTerm(jpKanji)
            }
            if (trad.isNotBlank()) {
                jpCandidates += trad
                addMatchTerm(trad)
            }
            jpCandidates += q
        } else if (ScriptConverter.containsKana(q)) {
            jpCandidates += q
        }

        // Add English word-order swap & Romaji -> Kana fallback for Latin queries
        if (ScriptConverter.isLatinName(q) && !ScriptConverter.isJavCode(q)) {
            enCandidates += q
            ScriptConverter.swapTwoWordOrder(q)?.let { swapped ->
                enCandidates += swapped
                addMatchTerm(swapped)
            }
            // Single-word Romaji stage names (e.g. "unpai", "tsubomi", "mihiro", "meguri")
            if (!q.contains(' ') && q.length in 3..12) {
                ScriptConverter.romajiToHiragana(q)?.let { hira ->
                    jpCandidates += hira
                    addMatchTerm(hira)
                    val kata = ScriptConverter.hiraganaToKatakana(hira)
                    if (kata != hira) {
                        jpCandidates += kata
                        addMatchTerm(kata)
                    }
                }
            }
        }

        // Build canonical Japanese & display aliases
        val canonicalJp = matchedEntries.firstOrNull()?.ja
            ?: dynamicNames.firstOrNull { ScriptConverter.containsKana(it) }
            ?: dynamicNames.firstOrNull { ScriptConverter.containsCjk(it) && it != q }
            ?: partialEntries.singleOrNull()?.ja

        val displayAliasList = LinkedHashSet<String>()
        matchedEntries.firstOrNull()?.let { e ->
            e.zh.firstOrNull()?.let { displayAliasList += it }
            e.en.firstOrNull()?.let { displayAliasList += it }
        }
        if (displayAliasList.isEmpty() && dynamicNames.isNotEmpty()) {
            dynamicNames.filter { it != canonicalJp }.take(2).forEach { displayAliasList += it }
        }

        return ResolvedQuery(
            originalQuery = q,
            canonicalJapanese = canonicalJp,
            japaneseCandidates = jpCandidates.toList(),
            englishCandidates = enCandidates.toList(),
            allMatchTerms = allTerms,
            displayAliases = displayAliasList.joinToString(" / "),
            matchedInDictionary = hasExactMatch
        )
    }

    /**
     * Returns a concise alias subtitle for an actress name (e.g. "樱空桃 / Momo Sakura") for UI display or notes.
     */
    fun getDisplayAliases(actressName: String): String {
        val selfFolded = ScriptConverter.foldForMatch(actressName)
        val extras = LinkedHashSet<String>()
        val exact = exactIndex[selfFolded]?.firstOrNull()
        if (exact != null) {
            if (ScriptConverter.foldForMatch(exact.ja) != selfFolded) extras += exact.ja
            exact.zh.firstOrNull { ScriptConverter.foldForMatch(it) != selfFolded }?.let { extras += it }
            exact.en.firstOrNull { ScriptConverter.foldForMatch(it) != selfFolded }?.let { extras += it }
        } else {
            dynamicGroups[selfFolded]?.forEach { alias ->
                val cleaned = JavBusFetcher.cleanActressName(alias)
                if (cleaned.isNotBlank() && ScriptConverter.foldForMatch(cleaned) != selfFolded) {
                    extras += cleaned
                }
            }
        }
        return extras.take(3).joinToString(" / ")
    }

    /**
     * Builds a fast local-filter predicate for Compose screens (matches Chinese, English, Japanese,
     * Simplified/Traditional/Shinjitai, and dash-less JAV codes).
     */
    fun buildLocalMatcher(rawQuery: String): (Array<out String>) -> Boolean {
        val q = rawQuery.trim()
        if (q.isEmpty()) return { true }

        val resolved = resolveLocal(q)
        val terms = resolved.allMatchTerms
        val compactCode = q.uppercase().replace("-", "").takeIf {
            it.length >= 3 && ScriptConverter.isJavCode(q)
        }

        return { fields ->
            var matched = false
            for (field in fields) {
                if (field.isEmpty()) continue
                val foldedField = ScriptConverter.foldForMatch(field)
                if (terms.any { term -> term.isNotEmpty() && foldedField.contains(term) }) {
                    matched = true
                    break
                }
                if (compactCode != null && field.uppercase().replace("-", "").contains(compactCode)) {
                    matched = true
                    break
                }
            }
            matched
        }
    }

    /**
     * Scans news article text for any known actresses from the multilingual dictionary
     * and returns their canonical Japanese names (up to [limit]).
     */
    fun findMentionedActresses(text: String, limit: Int = 4): List<String> {
        if (text.isBlank()) return emptyList()
        val foldedText = ScriptConverter.foldForMatch(text)
        if (foldedText.length < 2) return emptyList()
        val found = LinkedHashSet<String>()
        for (entry in entries) {
            if (found.size >= limit) break
            if (entry.ja in found) continue
            val candidates = buildList {
                add(entry.ja)
                addAll(entry.zh)
                addAll(entry.aliases)
                addAll(entry.en.filter { it.length >= 6 })
            }
            val hit = candidates.any { name ->
                val f = ScriptConverter.foldForMatch(name)
                f.length >= 2 && foldedText.contains(f)
            }
            if (hit) {
                found += entry.ja
            }
        }
        return found.toList()
    }

    fun entryCount(): Int = entries.size

    companion object {
        fun parseEntriesFromJson(rawJson: String): List<ActressAliasEntry> {
            val arr = runCatching { JSONArray(rawJson) }.getOrNull() ?: return emptyList()
            val list = ArrayList<ActressAliasEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val ja = obj.optString("ja").trim()
                if (ja.isEmpty()) continue
                list += ActressAliasEntry(
                    ja = ja,
                    zh = obj.optJSONArray("zh").toStringList(),
                    en = obj.optJSONArray("en").toStringList(),
                    aliases = obj.optJSONArray("aliases").toStringList()
                )
            }
            return list
        }

        private fun JSONArray?.toStringList(): List<String> {
            if (this == null) return emptyList()
            return buildList(length()) {
                for (i in 0 until length()) {
                    val s = optString(i).trim()
                    if (s.isNotEmpty()) add(s)
                }
            }
        }
    }
}

/**
 * Android singleton wrapper around [ActressNameEngine] that:
 * 1. Loads the built-in 670+ multilingual dictionary from `assets/actress_aliases.json`
 * 2. Persists newly discovered online aliases in SharedPreferences
 * 3. Provides online cross-language resolution (Wikipedia + Wikidata) for ANY actress not in the dictionary
 */
class ActressNameResolver private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val engine: ActressNameEngine

    init {
        val assetJson = runCatching {
            appContext.assets.open(ASSET_FILE).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrDefault("[]")

        engine = ActressNameEngine(
            initialEntries = ActressNameEngine.parseEntriesFromJson(assetJson),
            onPersistDynamic = { map -> persistDynamicAliases(map) }
        )
        engine.loadDynamicAliases(loadSavedDynamicAliases())
    }

    fun resolveLocal(query: String): ResolvedQuery = engine.resolveLocal(query)

    fun buildLocalMatcher(query: String): (Array<out String>) -> Boolean = engine.buildLocalMatcher(query)

    fun rememberAlias(vararg names: String) = engine.rememberAlias(*names)

    fun getDisplayAliases(actressName: String): String = engine.getDisplayAliases(actressName)

    fun findMentionedActresses(text: String, limit: Int = 4): List<String> = engine.findMentionedActresses(text, limit)

    /**
     * Resolves a query locally first; if it is a Chinese or English actress name not yet in the
     * dictionary or cache, queries Wikipedia cross-language links and Wikidata in parallel (short timeout)
     * to discover the actress's canonical Japanese name so EVERY AV actress can be found.
     */
    suspend fun resolveOnline(rawQuery: String): ResolvedQuery = withContext(Dispatchers.IO) {
        val q = rawQuery.trim()
        val local = engine.resolveLocal(q)
        if (q.isEmpty() || local.matchedInDictionary || ScriptConverter.isJavCode(q) || ScriptConverter.containsKana(q)) {
            return@withContext local
        }

        val discovered = withTimeoutOrNull(ONLINE_RESOLVE_TIMEOUT_MS) {
            coroutineScope {
                val wikiJob = async { runCatching { lookupWikipediaJaTitle(q) }.getOrNull() }
                val wikidataJob = async { runCatching { lookupWikidataLabels(q) }.getOrNull() }
                val wikiJa = wikiJob.await()
                val wd = wikidataJob.await()
                buildList {
                    if (!wikiJa.isNullOrBlank()) add(wikiJa)
                    if (wd != null) addAll(wd)
                }.distinct()
            }
        }.orEmpty()

        if (discovered.isNotEmpty()) {
            engine.rememberAlias(q, *discovered.toTypedArray())
            return@withContext engine.resolveLocal(q)
        }
        local
    }

    private fun lookupWikipediaJaTitle(query: String): String? {
        val lang = if (ScriptConverter.isLatinName(query)) "en" else "zh"
        val variants = buildList {
            add(query)
            if (lang == "zh") {
                val trad = ScriptConverter.toTraditionalChinese(query)
                if (trad != query) add(trad)
            }
        }

        // First try direct title lookup with redirects (super fast & exact)
        val titlesParam = URLEncoder.encode(variants.joinToString("|"), "UTF-8")
        val directUrl = "https://$lang.wikipedia.org/w/api.php?action=query&titles=$titlesParam&prop=langlinks&lllang=ja&redirects=1&format=json"
        parseWikiJaLangLink(httpGetShort(directUrl))?.let { return it }

        // Fallback to Wikipedia search generator
        val searchTerm = URLEncoder.encode(query, "UTF-8")
        val searchUrl = "https://$lang.wikipedia.org/w/api.php?action=query&generator=search&gsrsearch=$searchTerm&gsrlimit=3&prop=langlinks&lllang=ja&redirects=1&format=json"
        return parseWikiJaLangLink(httpGetShort(searchUrl))
    }

    private fun parseWikiJaLangLink(rawJson: String): String? {
        if (rawJson.isBlank()) return null
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null
        val pages = root.optJSONObject("query")?.optJSONObject("pages") ?: return null
        val keys = pages.keys()
        while (keys.hasNext()) {
            val page = pages.optJSONObject(keys.next()) ?: continue
            val links = page.optJSONArray("langlinks") ?: continue
            for (i in 0 until links.length()) {
                val link = links.optJSONObject(i) ?: continue
                val jaRaw = link.optString("*").ifBlank { link.optString("title") }.trim()
                val cleaned = cleanWikiTitle(jaRaw)
                if (cleaned.isNotBlank() && (ScriptConverter.containsKana(cleaned) || ScriptConverter.containsCjk(cleaned))) {
                    return cleaned
                }
            }
        }
        return null
    }

    private fun lookupWikidataLabels(query: String): List<String> {
        val lang = if (ScriptConverter.isLatinName(query)) "en" else "zh"
        val encoded = URLEncoder.encode(query, "UTF-8")
        val searchUrl = "https://www.wikidata.org/w/api.php?action=wbsearchentities&search=$encoded&language=$lang&limit=4&format=json"
        val searchJson = runCatching { JSONObject(httpGetShort(searchUrl)) }.getOrNull() ?: return emptyList()
        val results = searchJson.optJSONArray("search") ?: return emptyList()

        val actressKeywords = listOf("av", "actress", "porn", "adult", "idol", "model", "女优", "女優", "演员", "演員", "日本")
        var bestId: String? = null
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            val id = item.optString("id").trim()
            if (id.isEmpty()) continue
            val desc = item.optString("description").lowercase()
            if (actressKeywords.any { desc.contains(it) }) {
                bestId = id
                break
            }
            if (bestId == null) {
                val label = item.optString("label").trim()
                if (ScriptConverter.foldForMatch(label) == ScriptConverter.foldForMatch(query)) {
                    bestId = id
                }
            }
        }
        if (bestId == null) return emptyList()

        val entityUrl = "https://www.wikidata.org/w/api.php?action=wbgetentities&ids=$bestId&props=labels|aliases&languages=ja|en|zh|zh-hans|zh-hant&format=json"
        val entityJson = runCatching { JSONObject(httpGetShort(entityUrl)) }.getOrNull() ?: return emptyList()
        val entity = entityJson.optJSONObject("entities")?.optJSONObject(bestId) ?: return emptyList()
        val labels = entity.optJSONObject("labels") ?: return emptyList()

        val out = LinkedHashSet<String>()
        labels.optJSONObject("ja")?.optString("value")?.let { cleanWikiTitle(it) }?.takeIf { it.isNotBlank() }?.let { out += it }
        labels.optJSONObject("en")?.optString("value")?.let { cleanWikiTitle(it) }?.takeIf { it.isNotBlank() }?.let { out += it }
        labels.optJSONObject("zh")?.optString("value")?.let { cleanWikiTitle(it) }?.takeIf { it.isNotBlank() }?.let { out += it }
        labels.optJSONObject("zh-hans")?.optString("value")?.let { cleanWikiTitle(it) }?.takeIf { it.isNotBlank() }?.let { out += it }
        labels.optJSONObject("zh-hant")?.optString("value")?.let { cleanWikiTitle(it) }?.takeIf { it.isNotBlank() }?.let { out += it }
        return out.toList()
    }

    private fun cleanWikiTitle(title: String): String {
        return title
            .replace(Regex("""\s*[\(（][^\)）]*[\)）]\s*$"""), "")
            .trim()
    }

    private fun httpGetShort(urlStr: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 2500
            readTimeout = 3000
            setRequestProperty("User-Agent", "AvCatalogApp/1.0 (multilingual actress lookup)")
            setRequestProperty("Accept", "application/json")
        }
        return try {
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                ""
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun loadSavedDynamicAliases(): Map<String, Set<String>> {
        val raw = prefs.getString(KEY_DYNAMIC_ALIASES, null) ?: return emptyMap()
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyMap()
        val result = HashMap<String, Set<String>>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val arr = obj.optJSONArray(k) ?: continue
            val set = LinkedHashSet<String>()
            for (i in 0 until arr.length()) {
                val s = arr.optString(i).trim()
                if (s.isNotEmpty()) set += s
            }
            if (set.isNotEmpty()) result[k] = set
        }
        return result
    }

    private fun persistDynamicAliases(map: Map<String, Set<String>>) {
        val root = JSONObject()
        for ((k, v) in map) {
            val arr = JSONArray()
            v.forEach { arr.put(it) }
            root.put(k, arr)
        }
        prefs.edit().putString(KEY_DYNAMIC_ALIASES, root.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "actress_alias_cache"
        private const val KEY_DYNAMIC_ALIASES = "dynamic_aliases_v1"
        private const val ASSET_FILE = "actress_aliases.json"
        private const val ONLINE_RESOLVE_TIMEOUT_MS = 3800L

        @Volatile
        private var INSTANCE: ActressNameResolver? = null

        fun getInstance(context: Context): ActressNameResolver {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: ActressNameResolver(context).also { INSTANCE = it }
            }
        }
    }
}
