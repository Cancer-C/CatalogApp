package com.example.avcatalog.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class ActressNameResolverTest {

    private lateinit var engine: ActressNameEngine

    @Before
    fun setUp() {
        val assetCandidates = listOf(
            File("src/main/assets/actress_aliases.json"),
            File("app/src/main/assets/actress_aliases.json")
        )
        val jsonFile = assetCandidates.firstOrNull { it.exists() }
            ?: error("Could not locate actress_aliases.json")
        val entries = ActressNameEngine.parseEntriesFromJson(jsonFile.readText(Charsets.UTF_8))
        assertTrue("Expected rich dictionary (>300 entries), got ${entries.size}", entries.size > 300)
        engine = ActressNameEngine(entries)
    }

    @Test
    fun resolveSimplifiedChineseToJapanese() {
        assertEquals("桜空もも", engine.resolveLocal("樱空桃").canonicalJapanese)
        assertEquals("三上悠亜", engine.resolveLocal("三上悠亚").canonicalJapanese)
        assertEquals("深田えいみ", engine.resolveLocal("深田咏美").canonicalJapanese)
        assertEquals("波多野結衣", engine.resolveLocal("波多野结衣").canonicalJapanese)
        assertEquals("河北彩伽", engine.resolveLocal("河北彩花").canonicalJapanese)
        assertEquals("明里つむぎ", engine.resolveLocal("明里紬").canonicalJapanese)
        assertEquals("瀬戸環奈", engine.resolveLocal("濑户环奈").canonicalJapanese)
        assertEquals("大橋未久", engine.resolveLocal("大桥未久").canonicalJapanese)
        assertTrue("楓カレン" in engine.resolveLocal("枫花恋").japaneseCandidates)
        assertTrue("楓カレン" in engine.resolveLocal("枫可怜").japaneseCandidates)
        assertTrue("橋本ありな" in engine.resolveLocal("桥本有菜").japaneseCandidates)
        assertTrue("新ありな" in engine.resolveLocal("桥本有菜").japaneseCandidates)
        assertTrue("安齋らら" in engine.resolveLocal("安斋拉拉").japaneseCandidates)
        assertTrue("安齋らら" in engine.resolveLocal("宇都宫紫苑").japaneseCandidates)
    }

    @Test
    fun resolveTraditionalChineseToJapanese() {
        assertEquals("桜空もも", engine.resolveLocal("櫻空桃").canonicalJapanese)
        assertEquals("三上悠亜", engine.resolveLocal("三上悠亞").canonicalJapanese)
        assertEquals("深田えいみ", engine.resolveLocal("深田詠美").canonicalJapanese)
        assertEquals("瀬戸環奈", engine.resolveLocal("瀨戶環奈").canonicalJapanese)
        assertEquals("大橋未久", engine.resolveLocal("大橋未久").canonicalJapanese)
    }

    @Test
    fun resolveEnglishAndReversedRomajiToJapanese() {
        assertEquals("桜空もも", engine.resolveLocal("Momo Sakura").canonicalJapanese)
        assertEquals("桜空もも", engine.resolveLocal("Sakura Momo").canonicalJapanese)
        assertEquals("桜空もも", engine.resolveLocal("momo sakura").canonicalJapanese)
        assertEquals("三上悠亜", engine.resolveLocal("Yua Mikami").canonicalJapanese)
        assertEquals("三上悠亜", engine.resolveLocal("Mikami Yua").canonicalJapanese)
        assertEquals("波多野結衣", engine.resolveLocal("Yui Hatano").canonicalJapanese)
        assertEquals("波多野結衣", engine.resolveLocal("Hatano Yui").canonicalJapanese)
        assertEquals("深田えいみ", engine.resolveLocal("Eimi Fukada").canonicalJapanese)
        assertEquals("河北彩伽", engine.resolveLocal("Saika Kawakita").canonicalJapanese)
        assertEquals("大橋未久", engine.resolveLocal("Miku Ohashi").canonicalJapanese)
        assertEquals("大橋未久", engine.resolveLocal("Miku Oohashi").canonicalJapanese)
        assertEquals("伊藤舞雪", engine.resolveLocal("Mayuki Itou").canonicalJapanese)
        assertEquals("蒼井そら", engine.resolveLocal("Sola Aoi").canonicalJapanese)
        assertEquals("蒼井そら", engine.resolveLocal("Sora Aoi").canonicalJapanese)
        assertTrue("メロディー・雛・マークス" in engine.resolveLocal("Melody Marks").japaneseCandidates)
    }

    @Test
    fun nonDictionaryChineseScriptConversionToShinjitaiAndTraditional() {
        val resolved = engine.resolveLocal("樱井泽广")
        assertFalse(resolved.matchedInDictionary)
        assertTrue("桜井沢広" in resolved.japaneseCandidates)
        assertTrue("櫻井澤廣" in resolved.japaneseCandidates)

        assertEquals("黒川恵", ScriptConverter.toJapaneseKanji("黑川惠"))
        assertEquals("浜崎実栄", ScriptConverter.toJapaneseKanji("滨崎实荣"))
        assertEquals("渡辺遥", ScriptConverter.toJapaneseKanji("渡边遥"))
    }

    @Test
    fun romajiToKanaFallbackWorks() {
        assertEquals("つぼみ", ScriptConverter.romajiToHiragana("tsubomi"))
        assertEquals("うんぱい", ScriptConverter.romajiToHiragana("unpai"))
        assertEquals("さくら", ScriptConverter.romajiToHiragana("sakura"))
        assertEquals("カレン", ScriptConverter.hiraganaToKatakana(ScriptConverter.romajiToHiragana("karen")!!))
    }

    @Test
    fun localMatcherMatchesAcrossChineseEnglishJapaneseAndDynamicAliases() {
        // DB has Japanese "桜空もも", user searches Chinese or English
        val zhMatcher = engine.buildLocalMatcher("樱空桃")
        assertTrue(zhMatcher(arrayOf("IPZZ-965", "桜空もも", "桜空もも 新作")))

        val enMatcher = engine.buildLocalMatcher("Momo Sakura")
        assertTrue(enMatcher(arrayOf("IPZZ-965", "桜空もも", "桜空もも 新作")))

        val revEnMatcher = engine.buildLocalMatcher("Sakura Momo")
        assertTrue(revEnMatcher(arrayOf("IPZZ-965", "桜空もも", "桜空もも 新作")))

        // DB has Simplified "波多野结衣" (from stats.json), user searches English or Traditional
        assertTrue(engine.buildLocalMatcher("Yui Hatano")(arrayOf("AFHL-006", "波多野结衣", "")))
        assertTrue(engine.buildLocalMatcher("波多野結衣")(arrayOf("AFHL-006", "波多野结衣", "")))

        // DB has Simplified "大桥未久", user searches English or Traditional
        assertTrue(engine.buildLocalMatcher("Miku Ohashi")(arrayOf("MIDE-007", "大桥未久", "")))
        assertTrue(engine.buildLocalMatcher("大橋未久")(arrayOf("MIDE-007", "大桥未久", "")))

        // Dynamic runtime alias for any newly discovered actress
        engine.rememberAlias("测试新女优", "テスト新女優", "Test Newstar")
        assertTrue(engine.buildLocalMatcher("测试新女优")(arrayOf("TEST-001", "テスト新女優", "")))
        assertTrue(engine.buildLocalMatcher("Test Newstar")(arrayOf("TEST-001", "テスト新女優", "")))
        assertTrue(engine.buildLocalMatcher("Newstar Test")(arrayOf("TEST-001", "テスト新女優", "")))
    }

    @Test
    fun javBusFetcherFiltersNoiseCodesAndNormalizesEnglishStarUrls() {
        assertFalse(JavBusFetcher.isLikelyJavCode("XS-12"))
        assertFalse(JavBusFetcher.isLikelyJavCode("MD-12"))
        assertFalse(JavBusFetcher.isLikelyJavCode("UTF-8"))
        assertTrue(JavBusFetcher.isLikelyJavCode("IPZZ-965"))
        assertTrue(JavBusFetcher.isLikelyJavCode("MIRD-284"))
        assertTrue(JavBusFetcher.isLikelyJavCode("MIMK-200"))
        assertTrue(JavBusFetcher.isLikelyJavCode("HEYZO-0783"))

        assertEquals(
            "https://av.xuchen520.vip/star/r7y",
            JavBusFetcher.toCanonicalStarUrl("https://av.xuchen520.vip/en/star/r7y")
        )
        assertEquals(
            "https://av.xuchen520.vip/uncensored/star/78i",
            JavBusFetcher.toCanonicalStarUrl("https://av.xuchen520.vip/en/uncensored/star/78i")
        )

        val starSearchHtml = """
            <html><body>
              <a class="avatar-box text-center" href="https://av.xuchen520.vip/en/star/r7y">
                <div class="photo-frame"><img src="https://av.xuchen520.vip/pics/actress/r7y_a.jpg" title="Momo Sakura"></div>
                <div class="photo-info"><span>Momo Sakura</span></div>
              </a>
            </body></html>
        """.trimIndent()
        val stars = JavBusFetcher.parseStarsFromHtml(starSearchHtml, "https://av.xuchen520.vip/en/searchstar/Momo+Sakura")
        assertEquals(1, stars.size)
        assertEquals("Momo Sakura", stars[0].name)
        assertEquals("https://av.xuchen520.vip/star/r7y", stars[0].starUrl)
    }

    @Test
    fun javBusFetcherParsesMovieDetailCoverAndSampleScreenshots() {
        val urls = JavBusFetcher.buildMovieDetailUrls("SMBD-115", "https://av.xuchen520.vip/search/%E5%A4%A7%E6%A9%8B%E6%9C%AA%E4%B9%85")
        assertEquals("https://av.xuchen520.vip/SMBD-115", urls.first())
        assertTrue("https://av.xuchen520.vip/SMBD115" in urls)

        val detailHtml = """
            <html><body>
              <div class="screencap">
                <a class="bigImage" href="/imgs/cover/abc_b.jpg">
                  <img src="/imgs/cover/abc_b.jpg" />
                </a>
              </div>
              <div class="info">
                <p><span class="header">識別碼:</span> SMBD-115</p>
                <p><span class="header">發行日期:</span> 2015-01-23</p>
                <p><span class="header">長度:</span> 120分鐘</p>
              </div>
              <div id="sample-waterfall">
                <a class="sample-box" href="https://av.xuchen520.vip/imgs/sample/s1_l.jpg">
                  <div class="photo-frame"><img src="https://av.xuchen520.vip/imgs/sample/s1.jpg" /></div>
                </a>
                <a class="sample-box" href="https://pics.dmm.co.jp/digital/video/ipzz00965/ipzz00965jp-2.jpg">
                  <div class="photo-frame"><img src="https://pics.dmm.co.jp/digital/video/ipzz00965/ipzz00965-2.jpg" /></div>
                </a>
              </div>
            </body></html>
        """.trimIndent()

        val gallery = JavBusFetcher.parseMoviePreviewGallery(detailHtml, "https://av.xuchen520.vip/SMBD-115")
        assertEquals("https://av.xuchen520.vip/imgs/cover/abc_b.jpg", gallery.hdCoverUrl)
        assertEquals("2015-01-23", gallery.releaseDate)
        assertEquals("120分鐘", gallery.duration)
        assertEquals(2, gallery.screenshots.size)
        assertEquals("https://av.xuchen520.vip/imgs/sample/s1_l.jpg", gallery.screenshots[0].fullUrl)
        assertEquals("https://av.xuchen520.vip/imgs/sample/s1.jpg", gallery.screenshots[0].thumbUrl)
        assertEquals("https://pics.dmm.co.jp/digital/video/ipzz00965/ipzz00965jp-2.jpg", gallery.screenshots[1].fullUrl)
        assertEquals("https://pics.dmm.co.jp/digital/video/ipzz00965/ipzz00965-2.jpg", gallery.screenshots[1].thumbUrl)

        assertEquals(
            "2025-09-25",
            JavBusFetcher.extractReleaseDate("桜空もも9thベスト 宝石 10タイトル8時間 高清 IDBD-985 / 2025-09-25")
        )
        assertEquals(
            "桜空もも9thベスト 宝石 10タイトル8時間 高清",
            JavBusFetcher.stripTrailingMeta("桜空もも9thベスト 宝石 10タイトル8時間 高清 IDBD-985 / 2025-09-25", "IDBD-985")
        )
    }

    @Test
    fun avNewsFetcherParsesAllFiveSourceFormatsAndDetectsActressesAndCodes() {
        assertEquals(12, AvNewsFetcher.SOURCES.size)
        assertEquals(4, AvNewsFetcher.CATEGORIES.size)

        val wpJson = """
            [
              {
                "id": 101,
                "date": "2026-12-30T10:00:00",
                "link": "https://avno1tw.com/2026/12/sakura-momo-new/",
                "title": {"rendered": "桜空もも 最新作品 IPZZ-965 情報公開"},
                "excerpt": {"rendered": "<p>超人氣女優櫻空桃推出新作 IPZZ-965，完整劇照與發行日期曝光。</p>"},
                "_embedded": {
                  "wp:featuredmedia": [{"source_url": "https://avno1tw.com/wp-content/uploads/cover.jpg"}]
                }
              }
            ]
        """.trimIndent()
        val avno1 = AvNewsFetcher.SOURCES.first { it.id == "avno1tw" }
        val wpArticles = AvNewsFetcher.parseWpPostsJson(wpJson, avno1)
        assertEquals(1, wpArticles.size)
        assertEquals("2026-12-30", wpArticles[0].publishedAt)
        assertEquals("https://avno1tw.com/wp-content/uploads/cover.jpg", wpArticles[0].coverUrl)
        assertTrue("IPZZ-965" in wpArticles[0].extractedCodes)

        val mentioned = engine.findMentionedActresses("${wpArticles[0].title} ${wpArticles[0].summary}")
        assertTrue("桜空もも" in mentioned)

        val playno1 = AvNewsFetcher.SOURCES.first { it.id == "playno1" }
        val discuzHtml = """
            <html><body>
              <div class="xld">
                <dl class="bbda cl">
                  <dt class="xs2"><a href="article-55667-1.html">新人瀬戸環奈出道新作 SONE-614 深度評測</a></dt>
                  <dd class="xs2">最強新人登場，2026-12-28 正式發行</dd>
                  <dd><img src="data/attachment/portal/thumb.jpg" /><span class="xg1">2026-12-28</span></dd>
                </dl>
                <dl class="bbda cl">
                  <dt class="xs2"><a href="article-55668-1.html">三上悠亞最新動態回顧</a></dt>
                  <dd class="xs2">人氣女王近況分享</dd>
                </dl>
              </div>
            </body></html>
        """.trimIndent()
        val playArticles = AvNewsFetcher.parseHtmlList(discuzHtml, "http://www.playno1.com/portal.php?mod=list&catid=3", playno1)
        assertEquals(2, playArticles.size)
        assertEquals("http://www.playno1.com/article-55667-1.html", playArticles[0].url)
        assertEquals("2026-12-28", playArticles[0].publishedAt)
        assertTrue("SONE-614" in playArticles[0].extractedCodes)
    }

    @Test
    fun catalogHubFetcherParsesBoardsCategoriesAndActresses() {
        val sampleJson = """
            {
              "updatedAt": "2026-12-31 09:00 UTC",
              "boards": {
                "有碼|日榜": [
                  {"code": "IPZZ-965", "title": "桜空もも 新作 / 2026-12-01", "category": "有碼,字幕", "coverUrl": "https://example.com/1.jpg", "detailUrl": "https://av.xuchen520.vip/IPZZ-965"}
                ]
              },
              "categories": {
                "無碼": [
                  {"code": "FC2-PPV-1234567", "title": "FC2 限定 / 2026-12-10", "category": "無碼", "coverUrl": "https://example.com/2.jpg"}
                ]
              },
              "actresses": [
                {"name": "桜空もも", "tags": "推薦,有碼(女)", "avatarUrl": "https://example.com/a1.jpg", "notes": "人氣榜"},
                {"name": "しみけん", "tags": "男優,有碼(男)", "avatarUrl": "", "notes": "清水健"}
              ]
            }
        """.trimIndent()
        val hub = CatalogHubFetcher.parseHubJson(sampleJson)
        assertEquals("2026-12-31 09:00 UTC", hub.updatedAt)
        assertEquals(1, hub.boards["有碼|日榜"]?.size)
        assertEquals("IPZZ-965", hub.boards["有碼|日榜"]?.first()?.code)
        assertEquals(1, hub.categories["無碼"]?.size)
        assertEquals(2, hub.actresses.size)

        val merged = CatalogHubFetcher.mergeActressLists(
            listOf(ActressEntity(name = "桜空もも", tags = "本地", avatarUrl = "")),
            hub.actresses
        )
        assertEquals(2, merged.size)
        val momo = merged.first { it.name == "桜空もも" }
        assertEquals("https://example.com/a1.jpg", momo.avatarUrl)
        assertTrue(momo.tags.contains("本地") && momo.tags.contains("推薦"))

        assertEquals("メロディー・雛・マークス", JavBusFetcher.cleanActressName("メロディー・雛・マークス 有碼"))
        assertEquals("ライリー・リード", JavBusFetcher.cleanActressName("ライリー・リード 無碼"))
        assertEquals("白石真琴", JavBusFetcher.cleanActressName("白石真琴 有碼"))
    }

    @Test
    fun featureToolsFetcherParsesMagnetsAndCodes() {
        val sampleRss = """
            <rss><channel>
              <item>
                <title>IPZZ-965-C 1080p 中文字幕.mp4</title>
                <nyaa:infoHash>0123456789abcdef0123456789abcdef01234567</nyaa:infoHash>
                <nyaa:size>5.2 GiB</nyaa:size>
                <nyaa:seeders>42</nyaa:seeders>
                <pubDate>Wed, 30 Dec 2026 10:00:00 +0000</pubDate>
              </item>
            </channel></rss>
        """.trimIndent()
        val mags = FeatureToolsFetcher.parseNyaaRssXml(sampleRss)
        assertEquals(1, mags.size)
        assertTrue(mags[0].magnetUrl.startsWith("magnet:?xt=urn:btih:0123456789abcdef"))
        assertTrue(mags[0].hasSubtitle)
        assertTrue(mags[0].isHd)
        assertEquals(42, mags[0].seeders)

        val codes = FeatureToolsFetcher.extractCodesFromText("screenshot_IPZZ-965_frame02.jpg FC2-PPV-1234567")
        assertTrue("IPZZ-965" in codes)
        assertTrue("FC2-PPV-1234567" in codes)

        val links = FeatureToolsFetcher.buildEngineLinks("https://example.com/test.jpg")
        assertTrue(links.size >= 5)
        assertTrue(links[0].url.contains("yandex.com"))
    }
}
