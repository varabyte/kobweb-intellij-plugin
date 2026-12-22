package com.varabyte.kobweb.intellij.util.kobweb.route

import com.varabyte.kobweb.intellij.util.kobweb.route.LinkPath.UnknownSegmentsStrategy
import com.varabyte.kobweb.intellij.util.kobweb.route.LinkPath.UnknownSegmentsStrategy.MATCH_DYNAMIC
import com.varabyte.kobweb.intellij.util.kobweb.route.LinkPath.UnknownSegmentsStrategy.MATCH_ANYTHING
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*
import org.junit.Test

class LinkPathTest {
    /**
     * @param path A path written as text, where "$" marks a template expression, e.g. "/posts/$" for "/posts/$id"
     */
    private fun path(path: String, treatRelativeAsAbsolute: Boolean = false): LinkPath? =
        LinkPath.parse(parts(path), treatRelativeAsAbsolute)

    /** Like [path], but a path without a leading slash is parsed as if it had one (see [LinkPath.parse]). */
    private fun pathTreatingRelativeAsAbsolute(path: String): LinkPath? = path(path, treatRelativeAsAbsolute = true)

    private fun parts(path: String): List<LinkPath.Part> {
        val parts = path.split('$').flatMapIndexed { i, part -> if (i == 0) listOf(part) else listOf(null, part) }
        var offset = 0
        return parts.map { part ->
            val length = part?.length ?: 1 // A template expression is written as a single "$"
            LinkPath.Part(part, offset until offset + length).also { offset += length }
        }
    }

    private fun leadsTo(
        path: String,
        route: String,
        unknownSegmentsStrategy: UnknownSegmentsStrategy = MATCH_DYNAMIC,
    ) = path(path)!!.leadsTo(PageRoute(route), unknownSegmentsStrategy)

    private val LinkPath.segmentTexts: List<String?> get() = segments.map { it.text }
    private val LinkPath.segmentRanges: List<IntRange> get() = segments.map { it.sourceRange }

    @Test
    fun onlyAbsolutePathsWithinTheSiteAreParsed() {
        assertThat(path("/blog/post")?.segmentTexts).isEqualTo(listOf("blog", "post"))
        assertThat(path("/")?.segmentTexts).isEqualTo(listOf(""))
        assertThat(path("/blog/")?.segmentTexts).isEqualTo(listOf("blog", ""))

        assertThat(path("blog/post")).isNull()
        assertThat(path("https://example.com/blog")).isNull()
        assertThat(path("//example.com/blog")).isNull()
        assertThat(path("mailto:me@example.com")).isNull()
        assertThat(path("#comments")).isNull()
        assertThat(path("")).isNull()
        // We can't tell what a template expression at the start holds
        assertThat(path("$/post")).isNull()
    }

    @Test
    fun queryParametersAndFragmentsAreIgnored() {
        assertThat(path("/blog/post?sort=new")?.segmentTexts).isEqualTo(listOf("blog", "post"))
        assertThat(path("/blog/post#comments")?.segmentTexts).isEqualTo(listOf("blog", "post"))
        assertThat(path("/blog/?page=2")?.segmentTexts).isEqualTo(listOf("blog", ""))
        // Even if the query has a template expression
        assertThat(path("/blog/post?id=$")?.segmentTexts).isEqualTo(listOf("blog", "post"))
    }

    @Test
    fun segmentsWithTemplateExpressionsAreUnknown() {
        assertThat(path("/posts/$")?.segmentTexts).isEqualTo(listOf("posts", null))
        assertThat(path("/posts/post-$/edit")?.segmentTexts).isEqualTo(listOf("posts", null, "edit"))
    }

    @Test
    fun dotSegmentsAreResolvedLikeBrowsersDo() {
        assertThat(path("/blog/./post")?.segmentTexts).isEqualTo(listOf("blog", "post"))
        assertThat(path("/blog/../posts/new")?.segmentTexts).isEqualTo(listOf("posts", "new"))
        // Browsers can't go above the root
        assertThat(path("/../blog")?.segmentTexts).isEqualTo(listOf("blog"))
        // A dot segment at the end leaves a trailing slash
        assertThat(path("/blog/.")?.segmentTexts).isEqualTo(listOf("blog", ""))
        assertThat(path("/blog/post/..")?.segmentTexts).isEqualTo(listOf("blog", ""))
        assertThat(path("/blog/..")?.segmentTexts).isEqualTo(listOf(""))
        // The segments left keep their place in the source
        assertThat(path("/blog/../posts")?.segmentRanges).isEqualTo(listOf(9..13))

        // An unknown segment could hold several segments, so we can't tell what ".." leaves
        assertThat(path("/posts/$/../edit")).isNull()
        assertThat(path("/posts/$/./edit")?.segmentTexts).isEqualTo(listOf("posts", null, "edit"))
    }

    @Test
    fun relativePathsAreParsedAsIfFromTheRoot() {
        assertThat(pathTreatingRelativeAsAbsolute("users/bob")?.segmentTexts).isEqualTo(listOf("users", "bob"))
        // A leading slash makes no difference
        assertThat(pathTreatingRelativeAsAbsolute("/users/bob")?.segmentTexts).isEqualTo(listOf("users", "bob"))
        assertThat(pathTreatingRelativeAsAbsolute("users/bob?sort=new")?.segmentTexts).isEqualTo(listOf("users", "bob"))
        // Unlike an absolute path, a template expression at the start is just another unknown segment
        assertThat(pathTreatingRelativeAsAbsolute("$/posts")?.segmentTexts).isEqualTo(listOf(null, "posts"))

        assertThat(pathTreatingRelativeAsAbsolute("//example.com/users")).isNull()
    }

    @Test
    fun relativePathsCantLeaveTheirRoot() {
        assertThat(pathTreatingRelativeAsAbsolute("users/../hello")?.segmentTexts).isEqualTo(listOf("hello"))
        // e.g. an API path that would leave "/api/"
        assertThat(pathTreatingRelativeAsAbsolute("../hello")).isNull()
        assertThat(pathTreatingRelativeAsAbsolute("/../hello")).isNull()
        assertThat(pathTreatingRelativeAsAbsolute("a/../../../tricky/")).isNull()

        assertThat(LinkPath.escapesRoot(parts("../hello"))).isTrue()
        assertThat(LinkPath.escapesRoot(parts("a/../../../tricky/"))).isTrue()
        assertThat(LinkPath.escapesRoot(parts("users/../hello"))).isFalse()
        // An unknown segment could hold several segments, so we can't tell
        assertThat(LinkPath.escapesRoot(parts("users/$/../../hello"))).isFalse()
    }

    @Test
    fun relativePathSegmentRangesSayWhereEachSegmentWasWritten() {
        assertThat(pathTreatingRelativeAsAbsolute("users/bob")!!.segmentRanges).isEqualTo(listOf(0..4, 6..8))
        assertThat(pathTreatingRelativeAsAbsolute("/users/bob")!!.segmentRanges).isEqualTo(listOf(1..5, 7..9))
    }

    @Test
    fun relativePathsMatchRoutesFromTheRoot() {
        assertThat(pathTreatingRelativeAsAbsolute("users/bob")!!.matches(PageRoute("/users/{user}"))).isTrue()
        assertThat(pathTreatingRelativeAsAbsolute("users/$")!!.matches(PageRoute("/users/{user}"))).isTrue()
        assertThat(pathTreatingRelativeAsAbsolute("users")!!.matches(PageRoute("/users/{user}"))).isFalse()
    }

    @Test
    fun segmentRangesSayWhereEachSegmentWasWritten() {
        assertThat(path("/users/bob/posts")?.segmentRanges).isEqualTo(listOf(1..5, 7..9, 11..15))
        // Ranges stop where the query or fragment begins, and an empty segment has an empty range
        @Suppress("EmptyRange")
        assertThat(path("/blog/?page=2")?.segmentRanges).isEqualTo(listOf(1..4, 6 until 6))
        // A template expression is part of the segment it's in
        assertThat(path("/posts/post-$/edit")?.segmentRanges).isEqualTo(listOf(1..5, 7..12, 14..17))
    }

    @Test
    fun escapeSequencesBelongToTheWholeOfTheirSource() {
        // "/a\u002Fb", where the escape sequence decodes to a slash
        val path = LinkPath.parse(
            listOf(LinkPath.Part("/a", 0..1), LinkPath.Part("/", 2..7), LinkPath.Part("b", 8..8))
        )!!
        assertThat(path.segmentTexts).isEqualTo(listOf("a", "b"))
        assertThat(path.segmentRanges).isEqualTo(listOf(1..1, 8..8))
    }

    @Test
    fun partsTraceEachCharacterBackToTheSource() {
        // "/users/bob", written as is
        assertThat(LinkPath.Part("/users/bob", 0..9).sourceRangeOf(7)).isEqualTo(7..7)
        // "\u002F", which decodes to "/"
        assertThat(LinkPath.Part("/", 2..7).sourceRangeOf(0)).isEqualTo(2..7)
    }

    @Test
    fun partsCantBeLongerThanTheirSource() {
        assertThrows<IllegalArgumentException> { LinkPath.Part("/users", 0..1) }
    }

    @Test
    fun segmentsCantContainSeparators() {
        assertThrows<IllegalArgumentException> { LinkPath.Segment("users/bob", 0..8) }
        assertThrows<IllegalArgumentException> { LinkPath.Segment("post?sort=new", 0..12) }
        assertThrows<IllegalArgumentException> { LinkPath.Segment("post#comments", 0..12) }
    }

    @Test
    fun staticRoutesMatchTheSameText() {
        assertThat(leadsTo("/blog/post", "/blog/post")).isTrue()
        assertThat(leadsTo("/", "/")).isTrue()
        assertThat(leadsTo("/blog/post", "/blog/other")).isFalse()
        assertThat(leadsTo("/blog", "/blog/post")).isFalse()
        assertThat(leadsTo("/blog/post/extra", "/blog/post")).isFalse()
    }

    @Test
    fun trailingSlashesAreAddedOrRemovedToMakeAMatchIfNecessary() {
        assertThat(leadsTo("/blog", "/blog/")).isTrue()
        assertThat(leadsTo("/blog/", "/blog")).isTrue()
        // Except for the root, which the router leaves alone
        assertThat(leadsTo("/", "/blog")).isFalse()
    }

    @Test
    fun dynamicSegmentsMatchAnyNonEmptySegment() {
        assertThat(leadsTo("/users/bob/posts", "/users/{user}/posts")).isTrue()
        assertThat(leadsTo("/users//posts", "/users/{user}/posts")).isFalse()
        assertThat(leadsTo("/users/bob", "/users/{user}/posts")).isFalse()
    }

    @Test
    fun optionalSegmentsAlsoMatchMissingOrEmptySegments() {
        assertThat(leadsTo("/users/bob", "/users/{user?}")).isTrue()
        assertThat(leadsTo("/users/", "/users/{user?}")).isTrue()
        assertThat(leadsTo("/users", "/users/{user?}")).isTrue()
        assertThat(leadsTo("/users/bob/posts", "/users/{user?}")).isFalse()
    }

    @Test
    fun catchAllSegmentsMatchTheRestOfThePath() {
        assertThat(leadsTo("/docs/a", "/docs/{...path}")).isTrue()
        assertThat(leadsTo("/docs/a/b/c", "/docs/{...path}")).isTrue()
        assertThat(leadsTo("/docs", "/docs/{...path}")).isFalse()
        assertThat(leadsTo("/docs/", "/docs/{...path}")).isFalse()

        assertThat(leadsTo("/docs", "/docs/{...path?}")).isTrue()
        assertThat(leadsTo("/docs/a/b", "/docs/{...path?}")).isTrue()
    }

    @Test
    fun unknownSegmentsOnlyMatchDynamicSegments() {
        assertThat(leadsTo("/posts/$", "/posts/{post}")).isTrue()
        assertThat(leadsTo("/posts/$", "/posts/new")).isFalse()
        assertThat(leadsTo("/posts/$/edit", "/posts/{post}/edit")).isTrue()
        assertThat(leadsTo("/docs/$", "/docs/{...path}")).isTrue()
    }

    @Test
    fun routerPrecedenceIsUsedForConcretePaths() {
        val pages = listOf("/posts/new", "/posts/{post}", "/blog", "/blog/", "/docs/{...path}", "/docs/intro")
            .map { route -> PageDefinition(fqn = route, route = PageRoute(route), sourceElement = null) }
        fun routeLedToBy(path: String) = pages.findLedToBy(path(path)!!)?.route?.value

        // Static segments win over dynamic ones
        assertThat(routeLedToBy("/posts/new")).isEqualTo("/posts/new")
        assertThat(routeLedToBy("/posts/123")).isEqualTo("/posts/{post}")
        assertThat(routeLedToBy("/docs/intro")).isEqualTo("/docs/intro")
        // A trailing slash is only added or removed if the path as written doesn't match any page
        assertThat(routeLedToBy("/blog")).isEqualTo("/blog")
        assertThat(routeLedToBy("/blog/")).isEqualTo("/blog/")
        // Segments that aren't known until runtime only match dynamic segments
        assertThat(routeLedToBy("/posts/$")).isEqualTo("/posts/{post}")
        assertThat(routeLedToBy("/docs/$")).isEqualTo("/docs/{...path}")
    }

    @Test
    fun unknownSegmentsDontLeadToStaticPages() {
        val pages = listOf(PageDefinition(fqn = "/posts/new", route = PageRoute("/posts/new"), sourceElement = null))
        // Even though "$id" could be "new" at runtime
        assertThat(pages.findLedToBy(path("/posts/$")!!)).isNull()
    }

    @Test
    fun pathsWithoutUnknownSegmentsLeadToTheSameRoutesEitherWay() {
        for (unknownSegments in UnknownSegmentsStrategy.entries) {
            assertThat(leadsTo("/blog/post", "/blog/post", unknownSegments)).isTrue()
            assertThat(leadsTo("/blog", "/blog/", unknownSegments)).isTrue()
            assertThat(leadsTo("/blog/pots", "/blog/post", unknownSegments)).isFalse()
        }
    }

    @Test
    fun unknownSegmentsCanMatchAnything() {
        // Including static segments, e.g. if "$id" is "new"
        assertThat(leadsTo("/posts/$", "/posts/new", MATCH_ANYTHING)).isTrue()
        // Or several segments, e.g. if "$path" is "a/b"
        assertThat(leadsTo("/docs/$", "/docs/a/b", MATCH_ANYTHING)).isTrue()
        // Which also covers any segments after them, e.g. if "$id" is "new/x"
        assertThat(leadsTo("/posts/$/edit", "/posts/new/x/edit", MATCH_ANYTHING)).isTrue()
        // Or nothing at all
        assertThat(leadsTo("/posts/$", "/posts/", MATCH_ANYTHING)).isTrue()
    }

    @Test
    fun segmentsBeforeTheFirstUnknownOneMustMatch() {
        assertThat(leadsTo("/pots/$", "/posts/new", MATCH_ANYTHING)).isFalse()
        assertThat(leadsTo("/blog/posts/$", "/blog", MATCH_ANYTHING)).isFalse()
        assertThat(leadsTo("/users/bob/$", "/users/{user}/posts", MATCH_ANYTHING)).isTrue()
        assertThat(leadsTo("/docs/a/b/$", "/docs/{...path}", MATCH_ANYTHING)).isTrue()
    }
}
