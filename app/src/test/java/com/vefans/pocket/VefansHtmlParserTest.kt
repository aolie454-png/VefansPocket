package com.vefans.pocket

import com.vefans.pocket.data.model.PostContentBlock
import com.vefans.pocket.data.model.BoardRuleBlock
import com.vefans.pocket.data.parser.VefansHtmlParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.vefans.pocket.data.model.displayBody
import com.vefans.pocket.data.repository.PmBodyCache

class VefansHtmlParserTest {

    private val parser = VefansHtmlParser { raw ->
        val t = raw.trim()
        when {
            t.startsWith("http://bbs.vefans.com") -> t.replace("http://bbs.vefans.com", "https://bbs.kingto.info")
            t.startsWith("https://bbs.vefans.com") -> t.replace("https://bbs.vefans.com", "https://bbs.kingto.info")
            t.startsWith("https://bbs.18wos.org") -> t.replace("https://bbs.18wos.org", "https://bbs.kingto.info")
            t.startsWith("http") -> t
            t.startsWith("/") -> "https://bbs.kingto.info$t"
            else -> "https://bbs.kingto.info/$t"
        }
    }

    @Test
    fun parsePortal_extractsHighlightsAndCategories() {
        val html = """
            <html><body>
            <div id="toplist">
              <table>
                <tr id="category_HS">
                  <td><iframe src="/shopx.php"></iframe></td>
                  <td>
                    <div>
                      <span class="fifthhome"><a href="space.php?username=七十八">[七十八]</a></span>
                      <a href="viewthread.php?tid=256594" title="最新帖子&#10;所在论坛: 「OMSI提问区」&#10;主题标题: IOS怎么将广佛1.6地图导入openomsi？&#10;主题作者: 七十八&#10;发表时间: 2026-12-13 17:45&#10;浏览次数: 34 次&#10;回复次数: 2 次">IOS怎么将广佛...</a>
                    </div>
                  </td>
                  <td></td>
                  <td></td>
                </tr>
              </table>
            </div>
            <div id="category_66" class="mainbox cyberponk forumlist">
              <h3><a href="portal.php?gid=66">» OMSI 2巴士模拟中国门户</a></h3>
              <table>
                <tr>
                  <th width="50%">
                    <a href="forumdisplay.php?fid=42"><img class="iconabre" data-src="pic/42--.jpg" /></a>
                    <h2><b><a href="forumdisplay.php?fid=42">「OMSI庭院区」</a></b><em> (今日:29帖)</em></h2>
                    <p>游戏额外补丁下载、交流。</p>
                    <p>最後發表: <a href="redirect.php?tid=255261&goto=lastpost#lastpost">openOMSI使用教程</a> by <a href="space.php?username=静">静</a></p>
                  </th>
                </tr>
              </table>
            </div>
            </body></html>
        """.trimIndent()

        val portal = parser.parsePortal(html)
        assertEquals(1, portal.latestThreads.size)
        assertEquals("256594", portal.latestThreads[0].tid)
        assertEquals("IOS怎么将广佛1.6地图导入openomsi？", portal.latestThreads[0].title)
        assertEquals("34", portal.latestThreads[0].views)
        assertEquals(1, portal.categories.size)
        assertEquals("OMSI 2巴士模拟中国门户", portal.categories[0].name)
        assertEquals("42", portal.categories[0].boards[0].fid)
        assertEquals("29", portal.categories[0].boards[0].todayPosts)
        assertEquals("https://bbs.kingto.info/pic/42--.jpg", portal.categories[0].boards[0].iconUrl)
    }

    @Test
    fun parseForum_extractsThreadsTypesAndPagination() {
        val html = """
            <html><head><title>「OMSI庭院区」 - 模载联合支援站</title></head><body>
            <a href="forumdisplay.html?fid=42&filter=type&typeid=26">下载</a>
            <table>
              <tbody id="normalthread_255261">
                <tr>
                  <th>
                    <span id="thread_255261">
                      <div class="titlem"><em>[<a href="forumdisplay.html?fid=42&filter=type&typeid=26">下载</a>]</em></div>
                      <a href="viewthread.html?tid=255261&extra=page%3D1">openOMSI下载+使用教程</a>
                    </span>
                    <cite><div>
                      <a href="space.html?action=viewpro&uid=492119">口罩水里游・2026-10-1</a>
                      <span class="threadreplies">2584 / <em>47115</em></span>
                    </div></cite>
                  </th>
                </tr>
              </tbody>
            </table>
            <div class="pages"><strong>1</strong><a href="forumdisplay.html?fid=42&page=12" class="last">... 12</a></div>
            </body></html>
        """.trimIndent()

        val forum = parser.parseForum(html, "42", 1)
        assertEquals(1, forum.threads.size)
        assertEquals("255261", forum.threads[0].tid)
        assertEquals("下载", forum.threads[0].typeName)
        assertEquals("口罩水里游", forum.threads[0].author)
        assertEquals("2584", forum.threads[0].replies)
        assertEquals("47115", forum.threads[0].views)
        assertEquals(12, forum.totalPages)
    }

    @Test
    fun parseThread_extractsHiddenPaidAttachmentsAndRewritesMirrorUrls() {
        val html = """
            <html><head><title>测试Mod帖 - 模载联合支援站</title></head><body>
            <div id="foruminfo"><div id="nav"><a href="portal.php">首页</a> » <a href="forumdisplay.php?fid=145">「巴士mod」</a></div></div>
            <table id="pid9001">
              <tr>
                <td class="postauthor">
                  <cite><a href="space.html?uid=980">Lloyd Esq.</a></cite>
                  <div class="avatar"><img class="pic" src="http://bbs.vefans.com/attachments/avatar.jpg" /></div>
                </td>
                <td class="postcontent">
                  <div class="postinfo"><strong>1号车/楼主#</strong> 发布时间 2026-12-13 18:00</div>
                  <div class="postmessage">
                    <h2>宇通ZK6120原创涂装</h2>
                    <div id="postmessage_9001" class="t_msgfont">
                      欢迎体验！<a href="https://bbs.18wos.org/viewthread.php?tid=222235">前置依赖帖</a>
                      <div class="locked">本帖隐藏的内容需要回复才可以浏览</div>
                      <div class="pay_info">本主题需向作者支付 10 模汇 才能浏览 <a href="misc.php?action=pay&tid=255824">购买主题</a></div>
                    </div>
                  </div>
                  <div class="postattachlist">
                    <dl class="t_attachlist">
                      <dt><a href="attachment.php?aid=12345">yutong_mod.zip</a> (12.4 MB, 下载次数: 88)</dt>
                    </dl>
                  </div>
                </td>
              </tr>
            </table>
            </body></html>
        """.trimIndent()

        val detail = parser.parseThread(html, "255824", 1)
        assertEquals("宇通ZK6120原创涂装", detail.title)
        assertEquals("145", detail.fid)
        assertEquals(1, detail.posts.size)
        val post = detail.posts[0]
        assertEquals("https://bbs.kingto.info/attachments/avatar.jpg", post.avatarUrl)
        assertTrue(post.blocks.any { it is PostContentBlock.HiddenReplyRequired })
        assertTrue(post.blocks.any { it is PostContentBlock.PaidContent })
        val paragraph = post.blocks.filterIsInstance<PostContentBlock.RichParagraph>().first()
        assertEquals("https://bbs.kingto.info/viewthread.php?tid=222235", paragraph.spans.firstNotNullOf { it.linkUrl })
        assertEquals(1, post.attachments.size)
        assertEquals("yutong_mod.zip", post.attachments[0].fileName)
        assertEquals("12.4 MB", post.attachments[0].sizeText)
    }

    @Test
    fun parseThread_expandsImageAttachmentsDirectlyIntoPostBlocks() {
        val html = """
            <html><body>
            <table id="pid9002">
              <tr>
                <td class="postauthor"><cite><a href="space.html?uid=12">车友A</a></cite></td>
                <td class="postcontent">
                  <div class="postinfo"><strong>2#</strong> 2026-12-13 20:00</div>
                  <div class="postmessage"><div id="postmessage_9002" class="t_msgfont">发两张实景截图</div></div>
                  <div class="postattachlist">
                    <dl class="t_attachlist">
                      <dt><a href="attachment.php?aid=55501">bus_front.jpg</a> (512 KB, 下载次数: 12)</dt>
                    </dl>
                    <dl class="t_attachlist">
                      <dt><a href="attachment.php?aid=55502">bus_side.png</a> (840 KB)</dt>
                      <dd><p><img src="attachments/month_2612/bus_side.png" /></p></dd>
                    </dl>
                    <dl class="t_attachlist">
                      <dt><a href="attachment.php?aid=55503">bus_pack.zip</a> (38.5 MB)</dt>
                    </dl>
                  </div>
                </td>
              </tr>
            </table>
            </body></html>
        """.trimIndent()

        val detail = parser.parseThread(html, "300001", 1)
        val post = detail.posts[0]
        val images = post.blocks.filterIsInstance<PostContentBlock.Image>()
        assertEquals(2, images.size)
        assertTrue(images.any { it.url == "https://bbs.kingto.info/attachments/month_2612/bus_side.png" })
        assertTrue(images.any { it.url == "https://bbs.kingto.info/attachment.php?aid=55501&nothumb=yes" })
        // Only the non-image zip remains in the bottom attachment download panel
        assertEquals(1, post.attachments.size)
        assertEquals("bus_pack.zip", post.attachments[0].fileName)
    }

    @Test
    fun parseLoginForm_extractsFormHashAndSecurityQuestions() {
        val html = """
            <html><body>
            <form name="login" action="logging.html?action=login&loginsubmit=true">
              <input type="hidden" name="formhash" value="abc12345" />
              <select name="questionid">
                <option value="0">无安全提问</option>
                <option value="1">母亲的名字</option>
              </select>
            </form>
            </body></html>
        """.trimIndent()

        val form = parser.parseLoginForm(html)
        assertEquals("abc12345", form.formHash)
        assertEquals(2, form.securityQuestions.size)
        assertTrue(form.actionUrl.startsWith("https://bbs.kingto.info/"))
    }

    @Test
    fun parsePmList_extractsExplicitAndUidBasedAvatars() {
        val html = """
            <html><body>
            <table>
              <tr class="new">
                <td class="user"><a href="space.html?uid=492119">口罩水里游</a></td>
                <td><a href="pm.php?action=view&pmid=101">关于 openOMSI 补丁</a></td>
                <td>2026-12-13 19:20</td>
              </tr>
              <tr>
                <td class="avatar"><img src="http://bbs.vefans.com/attachments/custom_a.jpg" /></td>
                <td class="user"><a href="space.html?uid=980">Lloyd Esq.</a></td>
                <td><a href="pm.php?action=view&pmid=102">周年抽奖通知</a></td>
                <td>2026-12-13 18:05</td>
              </tr>
            </table>
            </body></html>
        """.trimIndent()

        val list = parser.parsePmList(html)
        assertEquals(2, list.size)
        assertEquals("https://bbs.kingto.info/customavatars/492119.png", list[0].avatarUrl)
        assertEquals(2, list[0].fallbackAvatarUrls.size)
        assertEquals("https://bbs.kingto.info/attachments/custom_a.jpg", list[1].avatarUrl)
        assertTrue(list[1].fallbackAvatarUrls.contains("https://bbs.kingto.info/customavatars/980.png"))
    }

    @Test
    fun parseChatRoomHtml_handlesLoginRequiredAndRealChatAjaxFragments() {
        val guestState = parser.parseChatRoomHtml("请先登录", null)
        assertTrue(guestState.requiresLogin)
        assertTrue(guestState.messages.isEmpty())

        val ajaxHtml = """
            <div>
              <strong><a href="space.php?uid=980">Lloyd Esq.</a></strong> [20:15]
              <div class="quote">原消息内容</div>
              欢迎使用掌上Vefans！
              <img src="images/smilies/general/xdd.gif" />
              <img src="./chat_images/demo.png" />
              <a onclick="quoteMsg('test')">引用</a>
            </div>
        """.trimIndent()
        val loggedInState = parser.parseChatRoomHtml(ajaxHtml, "Lloyd Esq.")
        assertTrue(!loggedInState.requiresLogin)
        assertEquals(1, loggedInState.messages.size)
        val msg = loggedInState.messages[0]
        assertEquals("Lloyd Esq.", msg.author)
        assertEquals("20:15", msg.timestamp)
        assertEquals("原消息内容", msg.quoteText)
        assertTrue(msg.content.contains("欢迎使用掌上Vefans"))
        assertEquals("https://bbs.kingto.info/customavatars/980.png", msg.avatarUrl)
        assertEquals(1, msg.smileyUrls.size)
        assertEquals(1, msg.imageUrls.size)
        assertTrue(msg.isSelf)

        // Screenshot real-world format: space-separated username or solo username before image
        val plainFormatHtml = """
            <div>buctsxk <img src="./chat_images/road.png" /></div>
            <div>buctsxk 自动建模说的是这种给chatgpt许愿建模嘛 <img src="images/smilies/general/xdd.gif" /></div>
            <div><span style="color:#999">20:56</span> <span style="color:#0055d5">buctsxk</span> 路口也能做</div>
        """.trimIndent()
        val parsedPlain = parser.parseChatRoomHtml(plainFormatHtml, null)
        assertEquals(3, parsedPlain.messages.size)
        assertEquals("buctsxk", parsedPlain.messages[0].author)
        assertEquals("", parsedPlain.messages[0].content)
        assertEquals(1, parsedPlain.messages[0].imageUrls.size)

        assertEquals("buctsxk", parsedPlain.messages[1].author)
        assertEquals("自动建模说的是这种给chatgpt许愿建模嘛", parsedPlain.messages[1].content)
        assertEquals(1, parsedPlain.messages[1].smileyUrls.size)

        assertEquals("buctsxk", parsedPlain.messages[2].author)
        assertEquals("20:56", parsedPlain.messages[2].timestamp)
        assertEquals("路口也能做", parsedPlain.messages[2].content)
    }

    @Test
    fun parseUserProfile_extractsRealUsernameAndAttachmentAvatarFromDiscuzSpace() {
        val spaceHtml = """
            <html><body>
            <div id="menu_top">
              <span>歡迎您 <a href="logging.html?action=logout&formhash=abcd1234">退出</a></span>
            </div>
            <div id="header">
              <div class="headerurl">
                <a href="space.html?uid=350756" class="spaceurl">http://bbs.kingto.info/space.php?uid=350756</a>
              </div>
            </div>
            <div id="module_userinfo">
              <div class="info">
                <table><tr><td>
                  <a href="space.html?action=viewpro&amp;uid=350756">
                    <img src="https://bbs.18wos.org/attachments/month_2508/20250825_1f61c66c0bf4b4364b8atLbvuMKX8sNu.jpg" width="160" height="160" />
                  </a>
                </td></tr></table>
              </div>
              <div class="username">慕黑</div>
              <div class="operation">
                <img src="mspace/default4/sendmail.gif" />
              </div>
            </div>
            </body></html>
        """.trimIndent()

        val profile = parser.parseUserProfile(spaceHtml)
        assertNotNull(profile)
        assertEquals("慕黑", profile!!.username)
        assertEquals("350756", profile.uid)
        assertEquals(
            "https://bbs.kingto.info/attachments/month_2508/20250825_1f61c66c0bf4b4364b8atLbvuMKX8sNu.jpg",
            profile.avatarUrl
        )
        assertEquals(
            "https://bbs.kingto.info/attachments/month_2508/20250825_1f61c66c0bf4b4364b8atLbvuMKX8sNu.jpg",
            parser.parseAvatarFromSpaceHtml(spaceHtml)
        )
    }

    @Test
    fun parseThread_extractsHiddenNoticeUnlockedNoticeCodeBlockAndAlignedQuote() {
        val html = """
            <html><body>
            <h1>OMSI 教程测试</h1>
            <div class="mainbox viewthread">
              <table id="pid900001">
                <tr>
                  <td class="postauthor"><cite><a href="space.php?uid=100">教程作者</a></cite></td>
                  <td class="postcontent">
                    <div class="postinfo">发表于 2026-12-13 21:00</div>
                    <div id="postmessage_900001" class="t_msgfont">
                      2.4. 在 model.cfg 中输入光照纹理<br />
                      <div class="quote">
                        <h5>&nbsp;引用框:</h5>
                        <blockquote>[mesh]          添加物体的命令<br />物体名称.o3d    模型文件的文件名和扩展名</blockquote>
                      </div>
                      <div class="blockcode">
                        <span class="headactions">複製代碼</span>
                        <h5>原始碼:</h5>
                        <code id="code0">[voicepath]<br />&lt;语音文件夹的路径，从 TicketPacks 文件夹开始&gt;</code>
                      </div>
                      <div class="notice" style="width: 500px">
                        <div class="rankbg">回帖后才可看到本帖隐藏内容。VIP贵宾免回帖。<br />乱打内容会被封号。可粘贴一句“感谢楼主分享”</div>
                      </div>
                      <div class="notice" style="width: 500px">
                        <div class="rankbg">您已可查看本帖隐藏内容。VIP贵宾免回帖。<br />乱打内容会被封号。可粘贴一句“感谢楼主分享”</div>
                      </div>
                    </div>
                  </td>
                </tr>
              </table>
            </div>
            </body></html>
        """.trimIndent()

        val detail = parser.parseThread(html, "99999", 1)
        assertEquals(1, detail.posts.size)
        val blocks = detail.posts[0].blocks

        val quote = blocks.filterIsInstance<PostContentBlock.Quote>().firstOrNull()
        assertNotNull(quote)
        assertEquals("引用", quote!!.title)
        assertTrue(quote.preserveFormatting)
        assertTrue(quote.content.contains("[mesh]          添加物体的命令"))

        val code = blocks.filterIsInstance<PostContentBlock.CodeBlock>().firstOrNull()
        assertNotNull(code)
        assertEquals("代码", code!!.title)
        assertTrue(code.code.contains("[voicepath]"))
        assertTrue(code.code.contains("<语音文件夹的路径，从 TicketPacks 文件夹开始>"))
        assertTrue(!code.code.contains("複製代碼"))

        val hidden = blocks.filterIsInstance<PostContentBlock.HiddenReplyRequired>().firstOrNull()
        assertNotNull(hidden)
        assertTrue(hidden!!.message.contains("回帖后才可看到本帖隐藏内容"))
        assertTrue(hidden.message.contains("感谢楼主分享"))

        val unlocked = blocks.filterIsInstance<PostContentBlock.UnlockedNotice>().firstOrNull()
        assertNotNull(unlocked)
        assertTrue(unlocked!!.message.contains("您已可查看本帖隐藏内容"))
    }

    @Test
    fun parseThread_extractsPostRatingsAndLastEditInfo() {
        val html = """
            <html><body>
            <h1>金河3.0 RD16电显</h1>
            <div class="mainbox viewthread">
              <table id="pid9861020">
                <tr>
                  <td class="postauthor"><cite><a href="space.php?uid=350756">慕黑</a></cite></td>
                  <td class="postcontent">
                    <div class="postinfo">发表于 2024-7-7 10:00</div>
                    <div id="postmessage_9861020" class="t_msgfont">
                      这是正文内容<br />
                      [<i> 本帖最後由 慕黑 於 2026-2-7 19:22 編輯 </i>]
                    </div>
                    <fieldset>
                      <div class="newrank">
                        <legend class="newranktitle"><a href="misc.html?action=viewratings&amp;tid=242243&amp;pid=9861020">本帖最近评分记录</a></legend>
                        <ul>
                          <div id="post_rate_9861020"></div>
                          <li>
                            <a href="space.html?uid=308196"><img src="/customavatars/308196.jpg" /></a>
                            <cite><a href="space.html?uid=308196">Alexander_3413</a></cite>下载积分<em>+700</em>
                            2024-7-7 21:44
                            <em>感谢分享</em>
                          </li>
                          <li>
                            <a href="space.html?uid=980"><img src="/customavatars/980.jpg" /></a>
                            <cite><a href="space.html?uid=980">Lloyd Esq.</a></cite>模载通汇<em>+10</em>
                            2026-10-25 21:05
                            <em>活動操作</em>
                          </li>
                        </ul>
                      </div>
                    </fieldset>
                  </td>
                </tr>
              </table>
            </div>
            </body></html>
        """.trimIndent()

        val detail = parser.parseThread(html, "242243", 1)
        assertEquals(1, detail.posts.size)
        val post = detail.posts[0]

        assertEquals("2026-2-7 19:22", post.lastEditTime)
        assertEquals("最后由 慕黑 于 2026-2-7 19:22 编辑", post.lastEditInfo)
        // Inline duplicate trailer should be stripped cleanly from body text
        val bodyText = post.blocks.filterIsInstance<PostContentBlock.RichParagraph>().joinToString("\n") { it.plainText }
        assertTrue(bodyText.contains("这是正文内容"))
        assertTrue(!bodyText.contains("本帖最後由"))

        assertEquals(2, post.ratings.size)
        assertEquals("Alexander_3413", post.ratings[0].rater)
        assertEquals("下载积分", post.ratings[0].creditName)
        assertEquals("+700", post.ratings[0].scoreDelta)
        assertEquals("2024-7-7 21:44", post.ratings[0].time)
        assertEquals("感谢分享", post.ratings[0].reason)
        assertEquals("https://bbs.kingto.info/customavatars/308196.jpg", post.ratings[0].avatarUrl)

        assertEquals("Lloyd Esq.", post.ratings[1].rater)
        assertEquals("模载通汇", post.ratings[1].creditName)
        assertEquals("+10", post.ratings[1].scoreDelta)
        assertEquals("活動操作", post.ratings[1].reason)
    }

    @Test
    fun parseUserProfile_extractsDesktopViewproStatsDetailsMedalsAndSpacePosts() {
        val spaceHtml = """
            <html><body>
            <div id="module_userinfo">
              <div class="status">狀態: <span>當前在線</span></div>
              <div class="info"><a href="space.html?action=viewpro&amp;uid=350756"><img src="https://bbs.18wos.org/attachments/month_2508/avatar.jpg" /></a></div>
              <div class="username">慕黑</div>
            </div>
            <div id="module_myblogs">
              <div class="center_subject"><ul><li><a href="blog.html?tid=250641">【原】中国通用景物包V2.5</a></li></ul></div>
              <div class="center_lastpost"><a href="forumdisplay.html?fid=127">「OMSI国产mod区」</a> | 2025-11-4</div>
            </div>
            </body></html>
        """.trimIndent()

        val viewproHtml = """
            <html><body>
            <table>
              <tr><th>用戶組</th><td>金牌驾驶员</td></tr>
              <tr><th>積分</th><td>1250</td></tr>
              <tr><th>下載積分</th><td>860</td></tr>
              <tr><th>模載通匯</th><td>42</td></tr>
              <tr><th>帖子總數</th><td>188</td></tr>
              <tr><th>註冊日期</th><td>2021-5-12</td></tr>
              <tr><th>上次訪問</th><td>2026-12-13 21:00</td></tr>
              <tr><th>在線時間</th><td>320 小时</td></tr>
              <tr><th>個人簽名</th><td>热爱巴士与场景制作</td></tr>
            </table>
            <div class="scrolling"><img src="images/common/medal_omsi.gif" alt="OMSI 认证作者" /></div>
            </body></html>
        """.trimIndent()

        val p1 = parser.parseUserProfile(spaceHtml)
        assertNotNull(p1)
        val merged = parser.parseUserProfile(viewproHtml, p1)
        assertNotNull(merged)

        assertEquals("慕黑", merged!!.username)
        assertEquals("350756", merged.uid)
        assertEquals("当前在线", merged.onlineStatus)
        assertEquals("金牌驾驶员", merged.userGroup)
        assertEquals("热爱巴士与场景制作", merged.signature)
        assertTrue(merged.creditsSummary.any { it.first == "下载积分" && it.second == "860" })
        assertTrue(merged.creditsSummary.any { it.first == "模载通汇" && it.second == "42" })
        assertTrue(merged.profileDetails.any { it.first == "注册日期" && it.second == "2021-5-12" })
        assertTrue(merged.profileDetails.any { it.first == "在线时间" && it.second == "320 小时" })
        assertEquals(1, merged.medals.size)
        assertEquals("OMSI 认证作者", merged.medals[0].title)
        assertEquals(1, merged.recentPosts.size)
        assertEquals("250641", merged.recentPosts[0].tid)

        // Regression test: memcp.php with `個人資料` heading & `公眾用戶組收費` & `下載積分` must NOT overwrite username/group or duplicate 积分
        val memcpNoisyHtml = """
            <html><body>
            <div class="side"><h2>個人資料</h2></div>
            <table>
              <tr><th>公眾用戶組收費</th><td>08 模載通匯 60 先令 公眾用戶組收費</td></tr>
              <tr><td>積分: 19752</td><td>下載積分: 249483 分</td></tr>
              <tr><td>模載通匯: 16889 先令</td><td>帖子: 1441</td></tr>
            </table>
            </body></html>
        """.trimIndent()
        val afterMemcp = parser.parseUserProfile(memcpNoisyHtml, merged)
        assertNotNull(afterMemcp)
        assertEquals("慕黑", afterMemcp!!.username)
        assertEquals("金牌驾驶员", afterMemcp.userGroup)
        assertEquals(1, afterMemcp.creditsSummary.count { it.first == "积分" })
        assertEquals("19752", afterMemcp.creditsSummary.first { it.first == "积分" }.second)
        assertEquals("249483 分", afterMemcp.creditsSummary.first { it.first == "下载积分" }.second)
    }

    @Test
    fun parseSmiliesAjaxPage_extractsLocalSmiliesImagesCodesAndPacks() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?><root><![CDATA[<h4><span id="_popup_smileytypes">本地表情</span></h4>
            <table summary="smilies">
              <tr>
                <td><img src="images/smilies/general/scramble.gif" alt="[pa]" /></td>
                <td><img src="images/smilies/general/az.jpg" alt="[啊这]" /></td>
                <td><img src="images/smilies/general/driver.gif" alt="[秋名山车神]" /></td>
              </tr>
            </table>
            <div class="pages"><strong>1</strong><a href="post.php?action=smilies&stypeid=8&page=2">2</a><a href="post.php?action=smilies&stypeid=8&page=4">4</a></div>
            <ul id="_popup_smileytypes_menu">
              <li><a href="post.php?action=smilies&amp;stypeid=3&amp;inajax=1">QQ表情</a></li>
              <li><a href="post.php?action=smilies&amp;stypeid=10&amp;inajax=1">皮揣子猫</a></li>
              <li><a href="post.php?action=smilies&amp;stypeid=2&amp;inajax=1">悠嘻猴</a></li>
            </ul>
            ]]></root>
        """.trimIndent()

        val parsed = parser.parseSmiliesAjaxPage(xml, "8")
        assertEquals("本地表情", parsed.packName)
        assertEquals(4, parsed.totalPages)
        assertEquals(3, parsed.items.size)
        assertEquals("[pa]", parsed.items[0].code)
        assertEquals("https://bbs.kingto.info/images/smilies/general/scramble.gif", parsed.items[0].imageUrl)
        assertEquals("[啊这]", parsed.items[1].code)
        assertEquals("[秋名山车神]", parsed.items[2].code)
        assertEquals(3, parsed.otherPacks.size)
        assertEquals("3" to "QQ表情", parsed.otherPacks[0])
    }

    @Test
    fun parseJavascriptModFeed_extractsFullTitlesAndTids() {
        val js = """
            document.write(" <a href='http://bbs.kingto.info/viewthread.php?tid=256583' title='【原】SK5105GP2_openOMSI无轨电车线网跟随补丁' style='color: green' target='_blank'>【原】SK5105GP2 ...</a><br /> <a href='http://bbs.kingto.info/viewthread.php?tid=256588' title='[车头]三菱Canter貨車' target='_blank'>[车头]三菱Canter貨車</a><br />");
        """.trimIndent()

        val items = parser.parseJavascriptModFeed(js, "OMSI 2 mod区")
        assertEquals(2, items.size)
        assertEquals("256583", items[0].tid)
        assertEquals("【原】SK5105GP2_openOMSI无轨电车线网跟随补丁", items[0].title)
        assertEquals("256588", items[1].tid)
        assertEquals("[车头]三菱Canter貨車", items[1].title)
    }

    @Test
    fun parseRealCapturedSnapshots_whenPresent() {
        val probeDir = java.io.File("""C:\Users\Administrator\.gemini\antigravity\brain\d30fffef-cdba-42fb-9640-fbf60f94df4e\scratch\probe""")
        if (!probeDir.exists()) return

        val portalFile = java.io.File(probeDir, "portal.html")
        if (portalFile.exists()) {
            val portal = parser.parsePortal(portalFile.readText(Charsets.UTF_8))
            assertTrue("Portal should parse categories", portal.categories.isNotEmpty())
            assertTrue("Portal should parse boards", portal.categories.sumOf { it.boards.size } >= 10)
            assertTrue("Portal should parse latest threads", portal.latestThreads.isNotEmpty())
            assertEquals("Portal should parse 4 moderator push cards", 4, portal.moderatorPushes.size)
            assertTrue(portal.moderatorPushes.all { it.title.isNotBlank() && it.imageUrl.startsWith("https://bbs.kingto.info/") })
        }

        val forum42File = java.io.File(probeDir, "forum_42.html")
        if (forum42File.exists()) {
            val forum = parser.parseForum(forum42File.readText(Charsets.UTF_8), "42", 1)
            assertTrue("Forum 42 should parse threads", forum.threads.isNotEmpty())
            assertTrue("Forum 42 should parse type filters", forum.typeFilters.isNotEmpty())
            val normal = forum.threads.filter { !it.isSticky }
            assertTrue("Normal threads should parse publish dates from td.author cite p", normal.count { it.postDate.isNotBlank() } >= 10)
            assertTrue("Normal threads should parse last reply time", normal.count { it.lastPostTime.isNotBlank() } >= 10)
        }

        val threadFile = java.io.File(probeDir, "thread_255824.html")
        if (threadFile.exists()) {
            val detail = parser.parseThread(threadFile.readText(Charsets.UTF_8), "255824", 1)
            assertTrue("Thread 255824 should parse posts", detail.posts.isNotEmpty())
            assertTrue("Thread 255824 should parse multiple pages", detail.totalPages >= 2)
            val firstPost = detail.posts[0]
            assertTrue("First post should parse desktop medals", firstPost.medals.size >= 5)
            assertTrue("First post should parse desktop profile stats", firstPost.authorStats.size >= 4)
            assertTrue("First post should parse verified Mod badges", firstPost.verifiedBadges.isNotEmpty())
            assertTrue("First post should preserve banner/rich blocks", firstPost.blocks.any { it is PostContentBlock.RichParagraph && it.isBannerCard })
            // Ensure hidden .t_attach popup menus do not leak into paragraphs
            val allText = firstPost.blocks.filterIsInstance<PostContentBlock.RichParagraph>().joinToString("\n") { it.plainText }
            assertTrue("Hidden t_attach popup should not leak", !allText.contains("581A1CEA6CFA2F5B8341A94830CCCDA8.jpg"))
        }

        val loginFile = java.io.File(probeDir, "login.html")
        if (loginFile.exists()) {
            val form = parser.parseLoginForm(loginFile.readText(Charsets.UTF_8))
            assertTrue("Login form should have formhash", form.formHash.isNotBlank())
            assertTrue("Login form should have security questions", form.securityQuestions.size >= 5)
        }
    }

    @Test
    fun parseThread_extractsInlineAttachFileIntoAttachments() {
        val html = """
            <html><body>
            <div id="nav"><a href="forumdisplay.php?fid=14">生活心情分享</a></div>
            <h1>【原】掌上Vefans v1.0.2</h1>
            <table id="pid999001" class="plhin">
              <tr>
                <td class="postauthor"><cite><a href="space.php?uid=350756">慕黑</a></cite></td>
                <td class="postcontent">
                  <div class="postinfo"><strong>1#</strong> 发表于 2026-12-14 13:16</div>
                  <div class="t_msgfont" id="postmessage_999001">
                    站内下载链接：<br />
                    <span style="white-space: nowrap" id="attach_888123" onmouseover="showMenu(this.id, false, 2)">
                      <img src="images/attachicons/rar.gif" border="0" class="absmiddle" alt="" />
                      <a href="attachment.php?aid=888123&amp;k=abc123&amp;t=1700000000" target="_blank"><strong>VefansPocket-v1.0.2-release.apk</strong></a> (2.05 MB)
                    </span>
                    <div class="t_attach" id="attach_888123_menu" style="position: absolute; display: none">
                      <a href="attachment.php?aid=888123&amp;k=abc123&amp;t=1700000000" target="_blank"><strong>下载</strong></a> (2.05 MB)<br />
                      2026-12-14 13:16, 下载次数: 12<br />
                    </div>
                  </div>
                </td>
              </tr>
            </table>
            </body></html>
        """.trimIndent()

        val detail = parser.parseThread(html, "256600", 1)
        assertEquals(1, detail.posts.size)
        val post = detail.posts[0]
        // Inline [attach] file attachment should be emitted in-place in post blocks (not duplicated at bottom)
        val inlineAttachments = post.blocks.filterIsInstance<PostContentBlock.Attachment>()
        assertEquals(1, inlineAttachments.size)
        assertEquals(0, post.attachments.size)
        val attach = inlineAttachments[0].item
        assertEquals("888123", attach.aid)
        assertEquals("VefansPocket-v1.0.2-release.apk", attach.fileName)
        assertEquals("2.05 MB", attach.sizeText)
        assertEquals("下载 12 次", attach.downloadsText)
        assertEquals(false, attach.isImage)
        assertTrue(attach.downloadUrl.contains("attachment.php?aid=888123"))
    }

    @Test
    fun parseAtMentions_extractsFloatingAtNoticeItemsFromLoggedInHtml() {
        val html = """
            <html><body>
            <div class="at-float-tip" id="atNoticeBoxContainer">
              <div class="at-float-tip-item" id="atNoticeBox_2437">
                <span>
                  <strong>ks161</strong>
                  在回帖@了你，<a href="redirect.php?goto=findpost&amp;pid=10536071&amp;ptid=256551" target="_blank">点击直达回帖</a>
                </span>
                <a class="close-btn" href="javascript:;" onclick="readAtNotice('2437', 0)">[关闭]</a>
              </div>
              <div class="at-float-tip-item" id="atNoticeBox_2368">
                <span>
                  <strong>991路75621</strong>
                  在回帖@了你，<a href="redirect.php?goto=findpost&amp;pid=10531364&amp;ptid=255669" target="_blank">点击直达回帖</a>
                </span>
                <a class="close-btn" href="javascript:;" onclick="readAtNotice('2368', 0)">[关闭]</a>
              </div>
            </div>
            </body></html>
        """.trimIndent()

        val mentions = parser.parseAtMentions(html)
        assertEquals(2, mentions.size)
        assertEquals("2437", mentions[0].noticeId)
        assertEquals("ks161", mentions[0].sender)
        assertEquals("256551", mentions[0].tid)
        assertEquals("10536071", mentions[0].pid)
        assertEquals("2368", mentions[1].noticeId)
        assertEquals("991路75621", mentions[1].sender)
        assertEquals("255669", mentions[1].tid)
    }

    @Test
    fun parseChatRoomHtml_separatesQuoteAndResolvesQuotedImage() {
        val html = """
            <div style="position:relative; margin-bottom:12px; padding-right:70px; line-height:1.6;"><span style="display:inline-block; padding:3px 10px; border-radius:8px; background:#d1fae5; color:#065f46;">SELLPIAN</span><span style="font-size:14px; color:var(--linkcolor);"> <a href="./chat_images/1797178008_727.png" target="_blank"><img src="./chat_images/1797178008_727.png" style="width:160px; height:90px;"></a></span><span onclick="quoteMsg('SELLPIAN|220300: [img]./chat_images/1797178008_727.png[/img]')" style="cursor:pointer;">[引用]</span></div>
            <div style="position:relative; margin-bottom:12px; padding-right:70px; line-height:1.6;"><span style="display:inline-block; padding:3px 10px; border-radius:8px; background:#d1fae5; color:#065f46;">李小泽ovo</span><span style="font-size:14px; color:var(--linkcolor);"> <div style="background:var(--quotebg); border-left:6px solid var(--quotesolid); padding:6px; margin:5px 0; font-size:12px; color:var(--quotecolor); border-radius:4px;">SELLPIAN: [图片]</div> 这啥啊哈哈哈哈哈哈哈哈</span><span onclick="quoteMsg('李小泽ovo|543171: [quote]SELLPIAN: [图片][/quote] 这啥啊哈哈哈哈哈哈哈哈')" style="cursor:pointer;">[引用]</span></div>
            <div style="position:relative; margin-bottom:12px; padding-right:70px; line-height:1.6;"><span style="display:inline-block; padding:3px 10px; border-radius:8px; background:#d1fae5; color:#065f46;">李小泽ovo</span><span style="font-size:14px; color:var(--linkcolor);"> <div style="background:var(--quotebg); border-left:6px solid var(--quotesolid); padding:6px; margin:5px 0; font-size:12px; color:var(--quotecolor); border-radius:4px;">Better01|491317: 存了下载积分进去找不到咋取出来了：（</div> 小游戏</span><span onclick="quoteMsg('李小泽ovo|543171: [quote]Better01|491317: 存了下载积分进去找不到咋取出来了：（[/quote] 小游戏')" style="cursor:pointer;">[引用]</span></div>
        """.trimIndent()

        val state = parser.parseChatRoomHtml(html, "慕黑")
        assertEquals(3, state.messages.size)

        // Removing the oldest row must not change the list keys of the remaining messages.
        val shifted = parser.parseChatRoomHtml(html.lines().drop(1).joinToString("\n"), "慕黑")
        assertEquals(state.messages.drop(1).map { it.id }, shifted.messages.map { it.id })
        val repeated = parser.parseChatRoomHtml(html + html, "慕黑").messages
        assertEquals(6, repeated.map { it.id }.distinct().size)

        val imgMsg = state.messages[0]
        assertEquals("SELLPIAN", imgMsg.author)
        assertEquals("220300", imgMsg.uid)
        assertEquals(listOf("https://bbs.kingto.info/./chat_images/1797178008_727.png"), imgMsg.imageUrls)

        val quoteImgReply = state.messages[1]
        assertEquals("李小泽ovo", quoteImgReply.author)
        assertEquals("543171", quoteImgReply.uid)
        assertEquals("SELLPIAN: [图片]", quoteImgReply.quoteText)
        assertEquals("https://bbs.kingto.info/./chat_images/1797178008_727.png", quoteImgReply.quoteImageUrl)
        assertEquals("这啥啊哈哈哈哈哈哈哈哈", quoteImgReply.content)

        val quoteTextReply = state.messages[2]
        assertEquals("Better01: 存了下载积分进去找不到咋取出来了：（", quoteTextReply.quoteText)
        assertEquals(null, quoteTextReply.quoteImageUrl)
        assertEquals("小游戏", quoteTextReply.content)
        for (i in 1..16) {
            val variant = html.replace("1797178008_727.png", "file$i.png").replace("SELLPIAN", "user$i")
            val reply = parser.parseChatRoomHtml(variant, null).messages[1]
            assertEquals("user$i: [图片]", reply.quoteText)
            assertTrue(reply.quoteImageUrl!!.endsWith("/file$i.png"))
            assertEquals(quoteImgReply.content, reply.content)
        }
    }

    @Test
    fun parsePmDetailBody_stripsDiscuzOriginalPmQuote() {
        val html = """
            <div class="pmmessage">
                桂林市景物暂不开放授权，可使用中国通用景物包V2.5，之后会发布V3.0版本<br />
                <strong>原始短消息：</strong>景物授权问题
                <div class="quote"><h5>引用框:</h5><blockquote>您好，我方“南滨市”地图申请使用桂林市地图景物，望通过，谢谢！</blockquote></div>
            </div>
        """.trimIndent()
        val body = parser.parsePmDetailBody(html)
        assertEquals("桂林市景物暂不开放授权，可使用中国通用景物包V2.5，之后会发布V3.0版本", body)

        val inlineNoSpace = """<div class="pmmessage">这个你们自己建模做吧<b>原始短消息:</b> 咨询</div>"""
        assertEquals("这个你们自己建模做吧", parser.parsePmDetailBody(inlineNoSpace))

        val b64Html = """<div class="pmmessage">NOTIF_B64:5bCK5pWs55qEIOaFlem7ke+8mjxiciAvPjxiciAvPuaCqOeahOS4u+mi</div>"""
        val decoded = parser.parsePmDetailBody(b64Html)
        assertTrue("Should decode NOTIF_B64 UTF-8 HTML, got: $decoded", decoded.contains("尊敬的") && decoded.contains("慕黑"))
    }

    @Test
    fun parseUserProfile_parsesTruncatedHttp500ViewproHtml() {
        val truncatedHtml = """
            <html><head><title>某泽的小窝 - Powered by Discuz!</title></head><body>
            <div id="module_userinfo">
              <div class="status">狀態: <span>當前離線</span></div>
              <div class="info"><table><tr><td><img src="https://bbs.vefans.com/attachments/month_2608/avatar.jpg" width="160" height="160"></td></tr></table></div>
              <div class="username">李小泽ovo</div>
            </div>
            <div id="module_userdetails">
              <table class="info">
                <tr><th>UID:</th><td>543171</td></tr>
                <tr><th>註冊日期:</th><td>2024-9-9</td></tr>
                <tr><th>上次訪問:</th><td>2026-12-14 16:23</td></tr>
                <tr><th>最後發表:</th><td>2026-12-14 22:35</td></tr>
                <tr><th>頁面訪問量:</th><td>7382</td></tr>
                <tr><th>勳章:</th><td><img src="images/common/12.gif" alt="特殊貢獻勋章"></td></tr>
                <tr><th>用戶組:</th><td><font color="ivory">超级贵宾 (SVIP)</font><span class="smalltxt">有效期至 2029-4-1</span></td></tr>
                <tr><th>發帖數級別:</th><td>業餘灌水員</td></tr>
                <tr><th>阅读权限:</th><td>150</td></tr>
                <tr><th>積分:</th><td>4822</td></tr>
                <tr><th>下载积分:</th><td>
        """.trimIndent()

        val parsed = parser.parseUserProfile(
            truncatedHtml,
            com.vefans.pocket.data.model.AuthSession(username = "李小泽ovo", uid = "543171"),
            isViewingOtherUser = true
        )
        assertNotNull(parsed)
        assertEquals("543171", parsed!!.uid)
        assertTrue("Expected SVIP userGroup, got: ${parsed.userGroup}", parsed.userGroup.contains("SVIP"))
        assertTrue("Expected medals parsed", parsed.medals.isNotEmpty())
        assertTrue("Expected creditsSummary non-empty", parsed.creditsSummary.any { it.second == "4822" || it.second == "150" })
        assertTrue("Expected profileDetails non-empty", parsed.profileDetails.any { it.second.contains("2024-9-9") })
        val prefix = truncatedHtml.substringBefore("下载积分")
        for (cut in prefix.length..truncatedHtml.length) {
            val partial = parser.parseUserProfile(truncatedHtml.take(cut), isViewingOtherUser = true)
            assertEquals("cut=$cut", "李小泽ovo", partial?.username)
            assertTrue(partial!!.userGroup.contains("SVIP"))
        }
    }

    @Test
    fun parseThread_keepsInlineAttachmentInsideUnlockedShowhideAfterPayment() {
        val html = """
            <html><body>
            <div id="nav"><a href="forumdisplay.php?fid=42">OMSI 2 mod区</a></div>
            <h1>[原] 付费模组测试</h1>
            <table id="pid777001" class="plhin">
              <tr>
                <td class="postauthor"><cite><a href="space.php?uid=1001">作者</a></cite></td>
                <td class="postcontent">
                  <div class="postinfo"><strong>1#</strong> 发表于 2026-12-15 10:00</div>
                  <div class="t_msgfont" id="postmessage_777001">
                    <div class="showhide">
                      <h4>本帖隐藏的内容</h4>
                      <span id="attach_998877">
                        <img src="images/attachicons/rar.gif" />
                        <a href="attachment.php?aid=998877&amp;k=xyz&amp;t=1700000000"><strong>PaidMod_v1.0.rar</strong></a> (12.5 MB)
                      </span>
                      <div class="t_attach" id="attach_998877_menu" style="display:none">
                        <a href="attachment.php?aid=998877&amp;k=xyz&amp;t=1700000000"><strong>下载</strong></a> (12.5 MB)<br />
                        2026-12-15 10:00, 下载次数: 5
                      </div>
                    </div>
                  </div>
                </td>
              </tr>
            </table>
            </body></html>
        """.trimIndent()
        val detail = parser.parseThread(html, "256999", 1)
        val post = detail.posts.first()
        val inlineAttachments = post.blocks.filterIsInstance<PostContentBlock.Attachment>()
        assertEquals(1, inlineAttachments.size)
        assertEquals("PaidMod_v1.0.rar", inlineAttachments[0].item.fileName)
        assertEquals(false, inlineAttachments[0].item.needsPurchase)
        val locked = html.replace("showhide", "notice").replace("本帖隐藏的内容", "回帖后才可看到")
        val hidden = parser.parseThread(locked, "7", 1).posts.single()
        assertTrue(hidden.blocks.any { it is PostContentBlock.HiddenReplyRequired })
        assertTrue(hidden.blocks.none { it is PostContentBlock.Attachment })
        for (id in 100001..100024) for (wrapper in listOf("showhide", "notice", "plain")) {
            val variant = html.replace("998877", id.toString()).replace("showhide", wrapper)
                .replace("PaidMod_v1.0.rar", "mod$id.zip")
                .let { if (wrapper == "notice") it.replace("本帖隐藏的内容", "您已可查看本帖隐藏的内容") else it }
            val floor = parser.parseThread(variant, "7", 1).posts.single()
            val file = floor.blocks.filterIsInstance<PostContentBlock.Attachment>().single().item
            assertEquals(id.toString(), file.aid)
            assertEquals("mod$id.zip", file.fileName)
            assertFalse(file.needsPurchase)
            assertTrue(floor.attachments.none { it.aid == file.aid })
        }
    }

    @Test
    fun parseProfileEditData_extractsAllTabsAndPreservesPassthroughFields() {
        val h2 = """
            <form name="reg" action="memcp.php?action=profile&typeid=2">
              <input type="hidden" name="formhash" value="abc12345" />
              <input type="text" name="nicknamenew" value="车友小明" />
              <input type="text" name="cstatusnew" value="老司机" />
              <input type="radio" name="gendernew" value="1" checked="checked" />
              <input type="text" name="bdaynew" value="1999-05-01" />
              <input type="text" name="locationnew" value="北京" />
              <input type="text" name="qqnew" value="123456" />
              <input type="text" name="icqnew" value="keep_icq" />
            </form>
        """.trimIndent()
        val h3 = """
            <form name="reg" action="memcp.php?action=profile&typeid=3">
              <input type="hidden" name="formhash" value="abc12345" />
              <input type="text" name="field_12new" value="掌上Vefans的" />
              <select name="field_16new">
                <option value="">- 請選擇 -</option>
                <option value="../history/omsismall.jpg" selected="selected">OMSI 2</option>
              </select>
            </form>
        """.trimIndent()
        val h4 = """
            <form name="reg" action="memcp.php?action=profile&typeid=4">
              <input type="text" name="urlavatar" value="https://example.com/a.jpg" />
              <input type="text" name="avatarwidthnew" value="160" />
              <input type="text" name="avatarheightnew" value="160" />
              <textarea name="bionew">热爱模拟巴士</textarea>
              <textarea name="signaturenew">[b]我的签名[/b]</textarea>
              <textarea name="biotradenew">保留店铺介绍</textarea>
            </form>
        """.trimIndent()
        val h5 = """
            <form name="reg" action="memcp.php?action=profile&typeid=5">
              <input type="radio" name="reply_notify" value="1" checked="checked" />
              <input type="checkbox" name="newsletternew" value="1" checked="checked" />
            </form>
        """.trimIndent()

        val parsed = parser.parseProfileEditData(null, h2, h3, h4, h5)
        assertEquals("abc12345", parsed.formHash)
        assertEquals("车友小明", parsed.nickname)
        assertEquals("1", parsed.gender)
        assertEquals("keep_icq", parsed.basicPassthrough["icqnew"])
        assertEquals("掌上Vefans的", parsed.devicePrefix)
        assertEquals("../history/omsismall.jpg", parsed.favWork1)
        assertEquals(2, parsed.favWork1Options.size)
        assertEquals("https://example.com/a.jpg", parsed.avatarUrl)
        assertEquals("热爱模拟巴士", parsed.bio)
        assertEquals("保留店铺介绍", parsed.personalPassthrough["biotradenew"])
        assertEquals("1", parsed.replyNotify)
        assertEquals(true, parsed.newsletter)
        assertEquals(false, parsed.showEmail)
    }

    @Test
    fun forumNameFromPortalBreadcrumbExcludesModerators() {
        val html = """
            <div id="foruminfo"><div id="nav">
                <p><a id="forumlist" href="portal.php">模载联合支援站</a> &raquo; 「游戏情报和预告」</p>
                <p>版主: <a class="notabs" href="space.html?username=ND-4">ND-4</a></p>
            </div></div>
        """.trimIndent()
        assertEquals("「游戏情报和预告」", parser.parseForum(html, "202", 1).forumName)
    }

    @Test
    fun profileGenderUsesLabelsAndOriginalRadioValues() {
        val html = """
            <form name="reg" action="memcp.php?action=profile&typeid=2">
                <label><input name="gendernew" type="radio" value="9" checked />女</label>
                <input name="gendernew" type="radio" value="0" />男
                <input name="gendernew" type="radio" id="private" value="3" /><label for="private">保密</label>
            </form>
        """.trimIndent()
        val data = parser.parseProfileEditData(null, html, null, null, null)
        assertEquals("9", data.gender)
        assertEquals(mapOf("9" to "女", "0" to "男", "3" to "保密"),
            data.genderOptions.associate { it.value to it.label })
    }

    @Test
    fun editLinkSupportsHtmlSuffix() {
        val html = """
            <table id="pid9002"><tr>
                <td class="postauthor"><cite><a href="space.html?uid=12">车友A</a></cite></td>
                <td class="postcontent"><div class="postmessage">正文</div>
                    <a href="post.html?action=edit&amp;tid=123&amp;pid=9002">編輯</a>
                </td>
            </tr></table>
        """.trimIndent()
        val post = parser.parseThread(html, "123", 1).posts.single()
        assertTrue(post.editUrl.orEmpty().endsWith("post.html?action=edit&tid=123&pid=9002"))
    }

    @Test
    fun pmPagerStopsAtLastPage() {
        val page = """<div class="pages"><a href="pm.html?folder=track&amp;page=1">1</a>
            <strong>2</strong><a href="pm.php?folder=track&amp;page=3">3</a></div>"""
        assertEquals(3, parser.nextPmPage(page, 2))
        assertEquals(null, parser.nextPmPage(page, 3))
    }

    @Test
    fun inboxFlagsOnlyUnreadReceivedMessages() {
        val html = """
            <table id="pmlist">
              <tr id="pmrow_101" class="new"><td><a href="pm.php?action=view&pmid=101">新消息</a></td></tr>
              <tr id="pmrow_102"><td><a href="pm.php?action=view&pmid=102">已读</a></td></tr>
              <tr id="pmrow_103"><td><img src="images/pm_new.gif"><a href="pm.php?action=view&pmid=103">未读</a></td></tr>
            </table>
        """.trimIndent()
        assertEquals(listOf(101L, 103L), parser.parsePmList(html).filter { it.isUnread }.map { it.pmid })
        assertTrue(parser.parsePmList(html, isSentFolder = true).none { it.isUnread })
    }

    @Test
    fun pmPreviewPrefersBodyAndNeverDisplaysGeneratedSubjects() {
        val html = """
            <table id="pmlist">
                <tr id="pmrow_104" class="new"><td><a href="pm.php?action=view&amp;pmid=104">Re: 站内私信</a></td></tr>
                <tr id="pmrow_103"><td><a href="pm.php?action=view&amp;pmid=103">Re: 1</a></td></tr>
                <tr id="pmrow_102"><td><a href="pm.php?action=view&amp;pmid=102">1</a></td></tr>
                <tr id="pmrow_101" class="new"><td><a data-preview="明天见" href="pm.php?action=view&amp;pmid=101">Re: 1</a></td></tr>
            </table>
        """.trimIndent()
        val messages = parser.parsePmList(html)
        assertEquals("新私信", messages[0].displayBody(null, false, true))
        assertEquals("正在加载正文…", messages[1].displayBody(null, true, false))
        assertEquals("明天见", messages[3].displayBody(null, false, true))
        val body = parser.parsePmDetailBody("<div class='pmmessage'>收到<br>明天见<div class='quote'>旧消息</div></div>")
        val sent = parser.parsePmList(html, true)[2]
        assertEquals("我：收到 明天见", sent.displayBody(body, false, true))
        assertEquals("收到\n明天见", sent.displayBody(body, false, false))
        assertEquals("1", messages[2].displayBody("1", false, true))
    }

    @Test
    fun pmCacheSurvivesReopenAndSeparatesAccountsAndFolders() {
        val dir = java.nio.file.Files.createTempDirectory("pm_cache").toFile()
        try {
            PmBodyCache(dir).write("uid:12", "r_103", "明天见")
            val reopened = PmBodyCache(dir)
            assertEquals("明天见", reopened.read("uid:12", "r_103"))
            assertEquals(null, reopened.read("uid:12", "s_103"))
            assertEquals(null, reopened.read("uid:34", "r_103"))
        } finally {
            dir.listFiles()?.forEach { it.delete() }
            dir.delete()
        }
    }

    @Test
    fun parseForum_keepsFullBoardRulesWithoutDroppingText() {
        val html = """
            <html><body>
            <table><tr><td id="rules">
              <span class="headactions recommendrules"><img id="rules_img" src="images/rules.gif" /></span>
              <h3>本版規則</h3>
              <center><div style="background:url(history/bus3.jpg) left 320px;font-weight:bold;color:#fff">
                <div style="float:left; width:50%"><br /><br />
                  <span style="color:yellow">欢迎来到《巴士模拟2》日（虾）常（丸）分享大家庭 (゜-゜)つロ</span><br />
                  .png上传限制3MB，.jpg上传限制5MB，.gif上传限制8MB；宽度小于1280px无损上传。<br />
                  推荐切换相册视图（下方按钮），便捷观赏每一主题展示图。
                </div>
                <div style="float:left; width:50%"><br /><br />
                  ① 本区仅为截图分享，并无资源下载，禁止回复「谢谢分享」，违者每帖扣除 500 下载积分。<br />
                  ② 每人每日最多发布三篇主题；请勿连续在不同主题下回复相同内容。<br />
                  ③ 谢绝使用隐藏代码强制回帖。
                </div>&nbsp</div></center>
            </td></tr></table>
            </body></html>
        """.trimIndent()

        val forum = parser.parseForum(html, "109", 1)
        val paragraphs = forum.rules.filterIsInstance<BoardRuleBlock.Paragraph>()
        assertEquals(6, paragraphs.size)
        val fullText = paragraphs.joinToString("\n") { it.plainText }

        assertTrue(fullText.contains("欢迎来到《巴士模拟2》日（虾）常（丸）分享大家庭 (゜-゜)つロ"))
        assertTrue(fullText.contains(".png上传限制3MB，.jpg上传限制5MB，.gif上传限制8MB；宽度小于1280px无损上传。"))
        assertTrue(fullText.contains("推荐切换相册视图（下方按钮），便捷观赏每一主题展示图。"))
        assertTrue(fullText.contains("① 本区仅为截图分享，并无资源下载，禁止回复「谢谢分享」，违者每帖扣除 500 下载积分。"))
        assertTrue(fullText.contains("② 每人每日最多发布三篇主题；请勿连续在不同主题下回复相同内容。"))
        assertTrue(fullText.contains("③ 谢绝使用隐藏代码强制回帖。"))
        // 网页自带的标题和按钮不属于规则正文，不应被当成规则内容展示。
        assertFalse(fullText.contains("本版規則"))
        assertFalse(fullText.contains("rules_img"))
        // 保留外层元素的加粗样式。
        assertTrue(paragraphs.first().spans.any { it.bold })

        val rich = parser.parseBoardRules(
            """
                <table><tr><td id="rules">
                  <div style="display:none">隐藏广告不该出现</div>
                  <div>点击 <a href="viewthread.php?tid=123"><b>这里</b></a><img src="images/rule.png" /></div>
                </td></tr></table>
            """.trimIndent()
        )
        val richParagraph = rich.filterIsInstance<BoardRuleBlock.Paragraph>().single()
        assertFalse(richParagraph.plainText.contains("隐藏广告"))
        assertEquals("点击 这里", richParagraph.plainText)
        val linked = richParagraph.spans.first { it.text == "这里" }
        assertEquals("https://bbs.kingto.info/viewthread.php?tid=123", linked.linkUrl)
        assertTrue(linked.bold)
        assertTrue(linked.underline)
        val ruleImage = rich.filterIsInstance<BoardRuleBlock.Image>().single()
        assertEquals("https://bbs.kingto.info/images/rule.png", ruleImage.url)
    }

    @Test
    fun ratingDetailsKeepCreditTypesAndPagination() {
        val html = """<div class="pages"><a href="viewthread.php?tid=7&amp;page=99">99</a></div>
            <div class="pages"><a href="misc.php?action=viewratings&amp;page=2">2</a></div>
            <div class="postmessage">原帖 +999</div>
            <table summary="查看評分記錄">
            <tr><td>下载积分 <span class="bold">+700</span> 分</td>
            <td class="user"><a href="space.html?uid=308196">Alexander_3413</a></td>
            <td class="time">2024-7-7 21:44</td><td>感谢分享</td></tr>
            <tr><td>模载通汇 <span class="bold">-10</span> 先令</td>
            <td class="user"><a href="space.php?uid=980">Lloyd Esq.</a></td>
            <td>2026-10-25 21:05</td><td>活動操作<br>理由有第二行</td></tr></table>"""
        val page = parser.ratingPage(html, 1)
        assertEquals(2, page.lastPage)
        assertEquals(listOf("下载积分", "模载通汇"), page.entries.map { it.creditName })
        assertEquals(listOf("+700", "-10"), page.entries.map { it.scoreDelta })
        assertEquals("308196", page.entries.first().raterUid)
        assertTrue(page.entries.last().reason.contains("第二行"))
        assertTrue(runCatching { parser.ratingPage("<div class='alert_error'>无权查看</div>", 1) }.isFailure)
        for (last in 2..20) {
            val variant = html.replace("viewratings&amp;page=2", "viewratings&amp;page=$last")
                .replace(">2</a>", ">$last</a>").replace("+700", "+$last")
            val result = parser.ratingPage(variant, 1)
            assertEquals(last, result.lastPage)
            assertEquals(listOf("+$last", "-10"), result.entries.map { it.scoreDelta })
        }
    }

    @Test
    fun ratingPageDoesNotFollowThreadPagination() {
        val html = """<div class="pages"><a href="viewthread.php?tid=7&amp;page=99">99</a></div>
            <table summary="评分记录"><tr><td>下载积分 +2 分</td><td>用户</td>
            <td>2026-12-16</td><td>感谢</td></tr></table>"""
        assertEquals(1, parser.ratingPage(html, 1).lastPage)
    }

    @Test
    fun rulesOnFirstPageOnlyAndKeepStyledHeadings() {
        val html = """<div id="rules"><h3>本版规则</h3>
            <center><font color="#cc0033" size="5">投稿须知</font></center>
            <center><div style="text-align:left"><ol start="3"><li>原创</li><li>转载</li></ol></div></center></div>"""
        val lines = parser.parseForum(html, "11", 1).rules.filterIsInstance<BoardRuleBlock.Paragraph>()
        assertEquals(listOf("投稿须知", "3. 原创", "4. 转载"), lines.map { it.plainText })
        assertEquals("START", lines.last().align.name)
        assertEquals("CENTER", lines.first().align.name)
        assertEquals("#cc0033", lines.first().spans.first().colorHex)
        assertTrue(lines.first().spans.first().fontScale > 1f)
        assertTrue(parser.parseForum(html, "11", 2).rules.isEmpty())
    }

    @Test
    fun boardRulesExcludeSortButtonsButRetainIllustrations() {
        val rules = parser.parseBoardRules("""
            <div id="rules">
              <a href="/forumdisplay.html?fid=145&filter=0&orderby=dateline&ascdesc=DESC"><img src="/images/button2.png"></a>
              <a href="/forumdisplay.html?fid=145&filter=0&orderby=lastpost&ascdesc=DESC"><img src="/images/button3.png"></a><br>
              <a href="forumdisplay.html?fid=127&filter=0&orderby=replies&ascdesc=DESC"><img src="http://bbs.18wos.org/images/button3.png"></a>
              <a href="https://bbs.kingto.info/forumdisplay.php?fid=42&amp;orderby=views">按浏览排序</a>
              <img src="/images/button2.png?v=1">
              <span>发帖格式</span><a href="viewthread.php?tid=12"><img src="/images/example.png"></a>
            </div>
        """)
        assertEquals("发帖格式", rules.filterIsInstance<BoardRuleBlock.Paragraph>().single().plainText)
        assertTrue(rules.filterIsInstance<BoardRuleBlock.Image>().single().url.endsWith("/images/example.png"))
    }

    @Test
    fun myThreadsUsesPageLinksOutsideTheTable() {
        val html = """<table><tr><td><a href="viewthread.html?tid=31">主题</a></td></tr></table>
            <span class="pages"><strong>2</strong><a href="my.html?item=threads&amp;page=1">1</a>
            <a class="last" href="my.html?item=threads&amp;page=12">... 12</a></span>"""
        val page = parser.parseMyRecordsPage(html, 2, true)
        assertEquals("31", page.results.single().tid)
        assertEquals(12, page.totalPages)
        assertEquals(2, page.currentPage)
        assertTrue(page.urlForPage(8)!!.endsWith("my.html?item=threads&page=8"))
    }

    @Test
    fun authorSearchKeepsSevenPagesAndLastPostOrderingAcrossNavigation() {
        val base = "search.php?searchid=277&orderby=lastpost&ascdesc=desc&searchsubmit=yes"
        val escaped = base.replace("&", "&amp;")
        val redirect = """<meta http-equiv="refresh" content="0; url=$escaped">"""
        val url = requireNotNull(parser.authorSearchRedirect(redirect, 1))
        val pager = """<div class="pages"><em>&nbsp;184&nbsp;</em><strong>1</strong>
            <a href="$escaped&amp;page=2">2</a><a href="$escaped&amp;page=7">7</a>
            <a class="next" href="$escaped&amp;page=2">››</a></div>"""
        val row = """<div class="threadlist"><table><tr><td><a href="viewthread.php?tid=42">主题</a>
            <a href="viewthread.php?tid=42&amp;page=17">17</a></td></tr></table></div>"""
        val first = parser.parseSearchResults(pager + row, "作者", 1, url)
        assertEquals("42", first.results.single().tid)
        assertEquals(7, first.totalPages)
        assertTrue(first.nextPageUrl!!.endsWith("$base&page=2"))
        assertTrue(first.urlForPage(7)!!.endsWith("$base&page=7"))
        val last = parser.parseSearchResults("""<div class="pages"><a href="?page=6">6</a><strong>7</strong></div>""" + row,
            "作者", 7, first.urlForPage(7))
        assertTrue(last.urlForPage(6)!!.endsWith("$base&page=6"))
        assertEquals(null, last.nextPageUrl)
    }

    @Test
    fun authorSearchUsesResultCountWhenOnlyPreviousPageIsLinked() {
        val rows = (31..60).joinToString("") { "<tr><td><a href='viewthread.php?tid=$it'>主题$it</a></td></tr>" }
        val html = """<div class="pages"><em>&nbsp;184&nbsp;</em><a href="?page=1">1</a><strong>2</strong></div>
            <table class="datatable">$rows</table>"""
        val url = "search.php?searchid=389&orderby=lastpost&ascdesc=desc&searchsubmit=yes&page=2"
        val page = parser.parseSearchResults(html, "作者", 2, url)
        assertEquals(7, page.totalPages)
        assertTrue(page.nextPageUrl!!.endsWith(url.dropLast(1) + "3"))
        assertEquals(null, parser.parseSearchResults(html.replace("184", "60"), "作者", 2, url).nextPageUrl)
    }

    @Test
    fun authorSearchPreservesSearchIdAndIgnoresThreadPageLinks() {
        val html = """<div class="pages"><a href="viewthread.php?tid=15&amp;page=88">88</a></div>
            <div class="pagination"><a href="search.html?searchid=901&amp;page=2&amp;orderby=lastpost">2</a>
            <a href="search.html?searchid=901&amp;page=7">7</a></div>"""
        val page = parser.parseSearchResults(html, "测试", 1, "search.php?searchid=901")
        assertEquals(7, page.totalPages)
        assertTrue(page.urlForPage(4)!!.endsWith("search.html?searchid=901&page=4&orderby=lastpost"))
    }

    @Test
    fun authorRedirectKeepsRequestedPageAndSearchId() {
        val html = """<meta http-equiv="refresh" content="0; url=?searchid=91&amp;page=1&amp;orderby=lastpost">"""
        assertEquals("search.php?searchid=91&page=4&orderby=lastpost", parser.authorSearchRedirect(html, 4))
        assertEquals("search.php?searchid=91&orderby=lastpost&page=3",
            parser.authorSearchRedirect(html.replace("page=1&amp;", ""), 3))
    }

    @Test
    fun keywordSearchRetainsExplicitNextAndLastLinks() {
        val html = """<div class="pages"><a class="next" href="search.php?searchid=83">下一页</a>
            <a class="last" href="search.php?searchid=83&amp;page=9">... 12</a></div>"""
        val result = parser.parseSearchResults(html, "巴士", 1)
        assertEquals(12, result.totalPages)
        assertTrue(result.nextPageUrl!!.endsWith("search.php?searchid=83"))
    }

    @Test
    fun fullPageWithoutPagerAllowsNextButShortPageStops() {
        fun rows(n: Int) = "<table class='datatable'>" + (1..n).joinToString("") {
            "<tr><td><a href='viewthread.php?tid=$it'>主题$it</a></td></tr>"
        } + "</table>"
        assertTrue(parser.parseMyRecordsPage(rows(30), 1, true).nextPageUrl!!.endsWith("item=threads&page=2"))
        val url = "https://bbs.kingto.info/search.php?searchid=9&page=2"
        assertEquals(url.dropLast(1) + "3", parser.parseSearchResults(rows(30), "用户", 2, url).nextPageUrl)
        assertEquals(null, parser.parseSearchResults(rows(5), "用户", 2, url).nextPageUrl)
    }

    @Test
    fun boardDescriptionsSkipWebShortcutsButKeepNormalLinks() {
        val html = """
            <div class="mainbox forumlist" id="category_66"><h3>OMSI 2</h3><table><tr>
              <th><h2><a href="forumdisplay.html?fid=109">OMSI日常区</a></h2>
                <p><span class="daily"><a href="forumdisplay.html?fid=148">截图大赛区入口</a></span></p>
                <p>最後發表 <a href="viewthread.html?tid=11">新帖</a></p></th>
              <th><h2><a href="forumdisplay.html?fid=127">OMSI国产mod区</a></h2>
                <p><span class="daily"><a href="viewthread.html?tid=213085">购买北京DLC</a></span></p></th>
              <th><h2><a href="forumdisplay.html?fid=169">OMSI 2 mod区</a></h2>
                <p>子版块：<a href="forumdisplay.html?fid=145">巴士mod</a></p></th>
              <th><h2><a href="forumdisplay.html?fid=42">OMSI庭院区</a></h2>
                <p>游戏额外补丁下载、交流。<span class="daily"><a href="viewthread.html?tid=7">入口</a></span></p></th>
            </tr></table></div>
        """
        val boards = parser.parsePortal(html).categories.single().boards
        assertEquals(listOf("", "", "子版块：巴士mod", "游戏额外补丁下载、交流。"), boards.map { it.description })
        assertEquals("11", boards.first().lastPostTid)
    }

    private fun pollHtml(
        pictures: String = "（2）<img src='two.jpg'><br>（1）<img src='one.jpg'>",
        header: String = "多選: 最多可選 2 項"
    ) = """
        <div id="foruminfo"><div id="nav"><a href="forumdisplay.html?fid=148">截图活动区</a></div></div>
        <div class="mainbox viewthread specialthread pollthread"><table><tr><td class="postcontent">
        <label>距結束還有: <strong>8 天</strong></label><h1>截图大赛投票</h1>
        <div class="postmessage"><font>$pictures</font>
        <form id="poll" action="misc.html?action=votepoll&amp;fid=148&amp;tid=256724">
        <input type="hidden" name="formhash" value="example">
        <div class="box pollpanel"><h4><span>投票項目 ( $header )</span><a>參與人數 9</a></h4>
        <table summary="poll panel"><tr>
        <td>1. &nbsp;（1）</td><td><input type="checkbox" name="pollanswers[]" value="81"></td><td>3 票 (25%)</td></tr>
        <tr><td>2. &nbsp;（2）</td><td><input type="checkbox" name="pollanswers[]" value="83"></td><td>9 票 (75%)</td></tr>
        <tr><td colspan="3"><button name="pollsubmit">投票</button></td></tr></table>
        </div></form></div></td></tr></table></div>
    """.trimIndent()

    @Test
    fun contestPollWithoutPidPairsByWorkNumberAndPreservesForumResults() {
        val thread = parser.parseThread(pollHtml(), "256724", 1)
        assertEquals(null, thread.accessDeniedMessage)
        assertEquals("148", thread.fid)
        val poll = requireNotNull(thread.poll)
        assertEquals(9, poll.participants)
        assertEquals(2, poll.maxChoices)
        assertTrue(poll.canVote)
        assertEquals(3, poll.options[0].votes)
        assertEquals(25f, poll.options[0].percent)
        assertTrue(poll.options[0].images.single().endsWith("one.jpg"))
        assertTrue(poll.options[1].images.single().endsWith("two.jpg"))
        assertTrue(poll.intro.none { it is PostContentBlock.Image })
        assertEquals(listOf("pollanswers[]" to "81", "pollanswers[]" to "83"), poll.answers(setOf("81","83")))
        assertTrue(runCatching { poll.answers(setOf("100")) }.isFailure)
    }

    @Test
    fun ambiguousPicturesStayInBodyAndClosedPollCannotSubmit() {
        val html = pollHtml("（2）<img src='a.jpg'>（2）<img src='b.jpg'>").replace("距結束還有", "投票已經結束")
        val poll = requireNotNull(parser.parseThread(html, "256724", 1).poll)
        assertFalse(poll.canVote)
        assertTrue(poll.options.all { it.images.isEmpty() })
        assertEquals(2, poll.intro.filterIsInstance<PostContentBlock.Image>().size)
        val missing = requireNotNull(parser.parseThread(pollHtml("（2）<img src='b.jpg'>"), "256724", 1).poll)
        assertTrue(missing.options[0].images.isEmpty())
        assertTrue(missing.options[1].images.single().endsWith("b.jpg"))
    }

    @Test
    fun ordinaryPollDoesNotMovePhotosAndRestrictsSingleVote() {
        val html = pollHtml(header = "单选").replace("截图大赛", "普通").replace("checkbox", "radio")
        val poll = requireNotNull(parser.parseThread(html, "256724", 1).poll)
        assertTrue(poll.options.all { it.images.isEmpty() })
        assertTrue(runCatching { poll.answers(setOf("81", "83")) }.isFailure)
        assertFalse(requireNotNull(parser.parseThread(html, "999", 1).poll).canVote)
        assertFalse(requireNotNull(parser.parseThread(html.replace("pollanswers[]", "other"), "256724", 1).poll).canVote)
    }

    @Test
    fun pollEditorUsesActualFieldsAndKeepsOrdinaryPostSeparate() {
        val html = """<form id="postform" action="post.php?action=newthread&amp;fid=148">
            <input name="formhash" value="test"><input name="polloptions[]">
            <input type="checkbox" name="multiple" value="1"><input name="maxchoices"><input name="expiration"></form>"""
        assertEquals(null, parser.parseNewThreadFormMeta(html, "148").pollFields)
        val fields = requireNotNull(parser.parseNewThreadFormMeta(html, "148", true).pollFields)
        val draft = com.vefans.pocket.data.model.PollDraft("甲\n乙\n丙", "2", "7")
        val encoded = fields.encode(draft)
        assertEquals(3, encoded.count { it.first == "polloptions[]" })
        assertEquals("2", encoded.toMap()["maxchoices"])
        assertEquals("7", encoded.toMap()["expiration"])
        assertTrue(runCatching { fields.encode(draft.copy(choices = "4")) }.isFailure)
        assertTrue(runCatching { fields.encode(draft.copy(text = "甲\n甲")) }.isFailure)
        val bulk = requireNotNull(parser.parseNewThreadFormMeta(html.replace("polloptions[]", "polloptions"), "148", true).pollFields)
        assertEquals("甲\r\n乙\r\n丙", bulk.encode(draft).toMap()["polloptions"])
    }

    @Test
    fun photoContestUsesNumberBeforeCaptionAndCanCalculateVoteShares() {
        val html = pollHtml("第 2 号<img src='bike.jpg'><br>第 1 号<img src='bus.jpg'>")
            .replace("截图大赛", "摄影大赛").replace("（1）", "第 1 号 公交").replace("（2）", "第 2 号 单车")
            .replace("(25%)", "").replace("(75%)", "")
        val poll = requireNotNull(parser.parseThread(html, "256724", 1).poll)
        assertTrue(poll.options.first().images.single().endsWith("bus.jpg"))
        assertEquals(75f, poll.options.last().percent)
    }

    @Test
    fun mobileForumRowUsesDesktopPollIconForSameThreadOnly() {
        val html = """<table><tbody id="stickthread_256724"><tr><th><a href="viewthread.html?tid=256724">比赛</a></th></tr></tbody>
            <tbody id="stickthread_256724"><tr><td class="icon"><img src="images/pollsmall.gif" alt="投票"></td></tr></tbody>
            <tbody id="normalthread_91"><tr><th><a href="viewthread.html?tid=91">普通帖子</a></th></tr></tbody></table>"""
        val threads = parser.parseForum(html, "148", 1).threads
        assertTrue(threads.first { it.tid == "256724" }.isPoll)
        assertFalse(threads.first { it.tid == "91" }.isPoll)
    }

    @Test
    fun pollEnforcesLongFormChoiceLimit() {
        val html = pollHtml(header = "多選：最多可選擇 1 項")
        val poll = requireNotNull(parser.parseThread(html, "256724", 1).poll)
        assertEquals(1, poll.maxChoices)
        assertTrue(runCatching { poll.answers(setOf("81", "83")) }.isFailure)
    }

    @Test
    fun pollFooterIsNotAnOptionEvenWithMultipleCells() {
        val html = pollHtml().replace(
            """<td colspan="3"><button name="pollsubmit">投票</button></td>""",
            """<td></td><td colspan="2"><button type="submit" name="pollsubmit">提交</button></td>"""
        )
        for (page in listOf(html, html.replace("pollanswers[]", "other"))) {
            val poll = requireNotNull(parser.parseThread(page, "256724", 1).poll)
            assertEquals(listOf("（1）", "（2）"), poll.options.map { it.label })
        }
        val realOption = html.replace("（2）</td>", "提交</td>")
        val poll = requireNotNull(parser.parseThread(realOption, "256724", 1).poll)
        assertEquals("提交", poll.options.last().label)
        assertEquals(listOf("pollanswers[]" to "83"), poll.answers(setOf("83")))
    }

    @Test
    fun pollOpenerUsesSpecialThreadProfileAndDoesNotBecomeAReply() {
        val author = """<td class="postauthor">
            <div class="admingr"><div class="avatar"><img class="pic" src="customavatars/405108.png"></div></div>
            <dl><dt>發起人</dt><dd><a href="space.html?username=host">host</a></dd>
            <dt><font color="wheat">模载版主委员会</font></dt><dd>&nbsp;</dd>
            <dt><img src="images/star_level3.gif"></dt><dd>&nbsp;</dd>
            <dt>開始時間</dt><dd>2026-12-20 16:35</dd></dl></td>"""
        val html = pollHtml().replace("</form></div></td>", "</form></div></td>$author")
        val thread = parser.parseThread(html, "256724", 1)
        val host = requireNotNull(thread.poll?.opener)
        assertEquals("host", host.author)
        assertTrue(host.isAuthor)
        assertEquals(1, host.floorNumber)
        assertEquals("模载版主委员会", host.userGroup)
        assertEquals("2026-12-20 16:35", host.postTime)
        assertTrue(host.avatarUrl!!.endsWith("customavatars/405108.png"))
        assertTrue(thread.posts.isEmpty())
        val replyHtml = """<table id="pid42"><tr><td class="postauthor"><cite><a href="space.php?uid=8">reader</a></cite></td>
            <td class="postcontent"><div class="postmessage">reply</div></td></tr></table>"""
        val replied = parser.parseThread(html.replace("username=host", "uid=7") + replyHtml, "256724", 1)
        assertEquals("7", replied.authorUid)
        assertFalse(replied.posts.single().isAuthor)
        assertEquals(2, replied.posts.single().floorNumber)
    }

    @Test
    fun pollDeadlineCountsDownFromForumDurationAndHandlesClosedOrUnknown() {
        fun pollWith(label: String) = requireNotNull(parser.parseThread(
            pollHtml().replace("距結束還有: <strong>8 天</strong>", label), "256724", 1
        ).poll)
        val poll = pollWith("距結束還有: <strong>8 天 1 小時 23 分鐘</strong>")
        assertEquals("距投票结束 8 天 1 小时 23 分钟", poll.deadlineLabel(0))
        assertEquals("距投票结束 7 天 23 小时 59 分钟", poll.deadlineLabel(84))
        assertEquals("距投票结束 1 分钟", pollWith("剩余 1 小时").deadlineLabel(59))
        assertTrue(poll.deadlineLabel(20000).contains("刷新确认"))
        assertEquals("投票已结束", pollWith("投票已經結束").deadlineLabel())
        assertEquals("未提供投票截止时间", pollWith("").deadlineLabel())
    }

    @Test
    fun readOnlyPollShowsResultsIncludingZeroVotes() {
        val html = pollHtml().replace(Regex("""<input type="checkbox"[^>]*>"""), "")
            .replace("3 票 (25%)", "0 票 (0%)").replace("9 票 (75%)", "9 票 (100%)")
        val results = requireNotNull(parser.parseThread(html, "256724", 1).poll)
        assertFalse(results.canVote)
        assertEquals("投票结果", results.status)
        assertEquals(listOf(0, 9), results.options.map { it.votes })
        assertEquals(listOf(0f, 100f), results.options.map { it.percent })
        val voted = html.replace("投票項目", "您已經參與投票")
        assertEquals("已参与投票", parser.parseThread(voted, "256724", 1).poll?.status)
    }

    @Test
    fun guestContestShowsAllWorksWithoutInventingVotes() {
        val pictures = (1..18).joinToString("<br>") { "（$it）<img src='attachments/$it.png'>" }
        val rows = (1..18).joinToString("") { "<tr><td>$it. &nbsp;（$it）</td><td></td><td></td></tr>" }
        val html = pollHtml(pictures, "多選: 最多可選 9 項").substringBefore("<table summary=") +
            "<table summary='poll panel'>$rows</table></div></form></div></td></tr></table></div>"
        val poll = requireNotNull(parser.parseThread(html, "256724", 1).poll)
        assertEquals(9, poll.maxChoices)
        assertEquals(18, poll.options.size)
        assertFalse(poll.canVote)
        assertTrue(poll.intro.isEmpty())
        poll.options.forEachIndexed { index, option ->
            assertTrue(option.images.single().endsWith("/${index + 1}.png"))
            assertEquals(null, option.votes)
            assertEquals(null, option.percent)
        }
    }

    @Test fun pageLinksKeepTheirOwnIdsAndIgnoreUnrelatedPages() {
        for (n in 2..40) {
            val redirect = """<meta http-equiv="refresh" content="0; url=?searchid=$n&amp;page=1&amp;orderby=lastpost">"""
            assertEquals("search.php?searchid=$n&page=$n&orderby=lastpost", parser.authorSearchRedirect(redirect, n))
            val pm = """<div class="pages"><a href="pm.php?folder=track&amp;page=$n">$n</a></div>"""
            assertEquals(n, parser.nextPmPage(pm, n - 1))
            assertEquals(null, parser.nextPmPage(pm, n))
            val records = """<table><tr><td><a href="viewthread.html?tid=31&amp;page=99">主题</a></td></tr></table>
                <span class="pages"><a class="last" href="my.html?item=threads&amp;page=$n">... $n</a></span>"""
            val page = parser.parseMyRecordsPage(records, 1, true)
            assertEquals(n, page.totalPages)
            assertTrue(page.urlForPage(n)!!.endsWith("my.html?item=threads&page=$n"))
        }
    }

    @Test fun pmQuoteSuffixAndBase64TransportPreserveBody() {
        for (n in 1..32) {
            val body = "私信$n 好的"
            val encoded = java.util.Base64.getEncoder().encodeToString(body.toByteArray())
            for (raw in listOf("NOTIF_B64:$encoded", "$body<b>原始短消息:</b>旧内容$n",
                "$body<br><strong>原始短消息：</strong><div class='quote'>原文</div>")) {
                assertEquals(body, parser.parsePmDetailBody("<div class='pmmessage'>$raw</div>"))
            }
        }
    }

    @Test fun forumTitleColorsAreValidRgbAndPollIconsStayOnTheirThread() {
        fun row(id: Int, color: String, icon: String = "") = """
            <tbody id="normalthread_$id"><tr><td class="icon">$icon</td>
            <th><span id="thread_$id"><a style="color:$color" href="viewthread.php?tid=$id">主题$id</a></span></th>
            </tr></tbody>"""
        for (r in 0..255 step 5) {
            val rows = row(71, "rgba($r, 16, 255, 0.8)", "<img src='pollsmall.gif'>") + row(72, "#ggg")
            val threads = parser.parseForum("<table>$rows</table>", "8", 1).threads
            assertEquals("#%02x10ff".format(r), threads.first().titleColorHex)
            assertEquals(null, threads.last().titleColorHex)
            assertEquals(listOf(true, false), threads.map { it.isPoll })
        }
    }

    @Test fun contestMatchingIsIndependentOfImageOrderAndVoteLimitIsStrict() {
        for (order in listOf(listOf(1, 2), listOf(2, 1))) for (n in 1..12) {
            val pictures = order.joinToString("<br>") { "（$it）<img src='$n-$it.jpg'>" }
            val poll = requireNotNull(parser.parseThread(pollHtml(pictures), "256724", 1).poll)
            assertEquals(listOf("$n-1.jpg", "$n-2.jpg"), poll.options.map { it.images.single().substringAfterLast('/') })
            for (max in 1..2) for (mask in 0..7) {
                val ids = listOf("81", "83", "99").filterIndexed { i, _ -> mask and (1 shl i) != 0 }.toSet()
                val result = runCatching { poll.copy(maxChoices = max).answers(ids) }
                assertEquals(ids.size in 1..max && "99" !in ids, result.isSuccess)
                if (result.isSuccess) assertEquals(ids.map { "pollanswers[]" to it }, result.getOrThrow())
            }
        }
    }

    @Test fun quoteHeaderKeepsOriginalFloorLinkWithoutTreatingBodyLinksAsSources() {
        val html = """
            <table id="pid321"><tr><td class="postauthor"><cite>作者</cite></td>
            <td class="postcontent"><div class="postinfo"><strong>12#</strong></div>
            <div id="postmessage_321" class="t_msgfont">
              <div class="quote"><h5><a href="redirect.php?goto=findpost&amp;ptid=77&amp;pid=120">原帖</a></h5>
                <blockquote>引用内容</blockquote></div>
              <div class="quote"><h5>引用</h5><blockquote>
                <a href="viewthread.php?tid=91#pid56">正文链接</a></blockquote></div>
            </div></td></tr></table>
        """.trimIndent()
        val quotes = parser.parseThread(html, "77", 1).posts.single().blocks.filterIsInstance<PostContentBlock.Quote>()
        assertEquals(2, quotes.size)
        assertTrue(quotes[0].sourceUrl.orEmpty().endsWith("redirect.php?goto=findpost&ptid=77&pid=120"))
        assertEquals(null, quotes[1].sourceUrl)
    }

    @Test fun explicitZoomFileBeatsPreviewAndThumbnail() {
        val html = """
            <table id="pid9001"><tr>
              <td class="postauthor"><cite><a href="space.html?uid=980">Alice</a></cite></td>
              <td class="postcontent">
                <div class="postinfo"><strong>1#</strong></div>
                <div class="postmessage"><div id="postmessage_9001" class="t_msgfont">
                  <img src="a.jpg.thumb.jpg" file="a-preview.jpg" zoomfile="full.jpg" onclick="zoom(this)" />
                </div></div>
              </td>
            </tr></table>
        """.trimIndent()
        val image = parser.parseThread(html, "7", 1).posts.first().blocks
            .filterIsInstance<PostContentBlock.Image>().first()
        assertTrue(image.url.endsWith("/a.jpg.thumb.jpg"))
        assertTrue(image.originalUrl.orEmpty().endsWith("/full.jpg"))
    }

    @Test fun inboxDetectsTemplateMarkersAndHonorsExplicitReadState() {
        val html = """
            <table id="pmlist"><tbody>
              <tr id="pmrow_111"><td><img src="images/default/pm_unread.gif"><a href="pm.php?action=view&amp;pmid=111">甲</a></td></tr>
              <tr id="pmrow_112"><td><a href="pm.php?action=view&amp;pmid=112" style="font-weight: 700">乙</a></td></tr>
              <tr><td class="new"><a id="pm_view_113" href="pm.php?action=view">丙</a></td></tr>
              <tr id="pmrow_114"><td><img title="已讀"><b><a href="pm.php?action=view&amp;pmid=114">丁</a></b></td></tr>
              <tr id="pmrow_115"><td><img title="未读短消息"><a href="pm.php?action=view&amp;pmid=115">戊</a></td></tr>
            </tbody></table>
        """.trimIndent()
        val rows = parser.parsePmList(html)
        assertEquals(listOf(111L, 112L, 113L, 115L), rows.filter { it.isUnread }.map { it.pmid })
        assertTrue(rows.single { it.pmid == 113L }.detailUrl.orEmpty().endsWith("pm.php?action=view&pmid=113"))
        assertTrue(rows.single { it.pmid == 114L }.explicitlyRead)
        assertFalse(parser.parsePmList(html, isSentFolder = true).any { it.isUnread })
    }
}
