package com.vefans.pocket

import com.vefans.pocket.data.model.PostContentBlock
import com.vefans.pocket.data.parser.VefansHtmlParser
import org.junit.Assert.assertEquals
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
}
