package btm.m.auraplayer.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KugouCollectionTest {
    @Test
    fun collectedPlaylistResponseReadsNestedInfoListId() {
        val json = JSONObject(
            """{"status":1,"error_code":0,"data":{"info":{"listid":987654,"name":"测试歌单"}}}""",
        )
        assertEquals("987654", parseKugouCollectedListId(json))
    }

    @Test
    fun collectedPlaylistResponseFallsBackToTopLevelListId() {
        assertEquals("123", parseKugouCollectedListId(JSONObject("""{"status":1,"data":{"listid":123}}""")))
        assertEquals("456", parseKugouCollectedListId(JSONObject("""{"status":1,"info":{"list_id":"456"}}""")))
    }

    @Test
    fun originMetadataSeparatesCopiedPlaylistFromOwnedPlaylist() {
        val copied = JSONObject(
            """{
              "global_collection_id":"new_collection_9_1000_2000",
              "listid":"2000",
              "list_create_gid":"collection_3_1782943844_87",
              "list_create_userid":"1782943844",
              "list_create_listid":"87",
              "type":"1"
            }""",
        )
        val (originGcid, sourceUser, sourceList) = parseKugouPlaylistOrigin(
            copied,
            ownCollectionId = "new_collection_9_1000_2000",
            ownListId = "2000",
        )
        assertEquals("collection_3_1782943844_87", originGcid)
        assertEquals("1782943844", sourceUser)
        assertEquals("87", sourceList)

        val own = JSONObject(
            """{"global_collection_id":"mine_1_10_20","listid":"20","list_create_listid":"20","list_create_userid":"10"}""",
        )
        val (ownOrigin, _, ownSourceList) = parseKugouPlaylistOrigin(own, "mine_1_10_20", "20")
        assertEquals("", ownOrigin)
        assertEquals("", ownSourceList)
    }

    @Test
    fun copiedPlaylistMatchesOriginalByGcidOrSourceParts() {
        val copy = KugouPlaylist(
            globalCollectionId = "new_collection_9_1000_2000",
            listId = "2000",
            name = "收藏的歌单",
            artwork = "",
            count = 12,
            type = 1,
            source = 0,
            originGlobalCollectionId = "collection_3_1782943844_87",
            sourceUserId = "1782943844",
            sourceListId = "87",
        )
        assertTrue(copy.isCollectedCopy)
        assertTrue(copy.matchesCollectedOrigin("collection_3_1782943844_87"))
        assertTrue(copy.matchesCollectedOrigin("collection_99_1782943844_87"))
        assertFalse(copy.matchesCollectedOrigin("collection_3_1782943844_88"))

        val typeZeroCopy = copy.copy(type = 0)
        assertTrue(typeZeroCopy.isCollectedCopy)

        val own = copy.copy(
            type = 0,
            name = "我的歌单",
            originGlobalCollectionId = "",
            sourceUserId = "",
            sourceListId = "",
        )
        assertFalse(own.isCollectedCopy)
        assertFalse(own.matchesCollectedOrigin("collection_3_1782943844_87"))
    }

    @Test
    fun likedPlaylistIsNeverTreatedAsCollectedCopy() {
        val liked = KugouPlaylist(
            globalCollectionId = "liked",
            listId = "2",
            name = "我喜欢的音乐",
            artwork = "",
            count = 3,
            type = 1,
            source = 0,
            isDef = 2,
            sourceListId = "87",
        )
        assertFalse(liked.isCollectedCopy)
    }

    @Test
    fun copiedTrackAddDataUsesRequiredFourFields() {
        val first = KugouSong(
            hash = "ABC",
            title = "歌名|带,分隔",
            artist = "歌手",
            album = "专辑",
            albumId = "7788",
            artistId = "11",
            durationMs = 1000L,
            artwork = "",
            albumAudioId = "9900",
            vip = false,
            lyricRef = "",
        )
        val second = first.copy(hash = "DEF", title = "第二首", albumId = "", albumAudioId = "")
        assertEquals("歌名 带 分隔|ABC|7788|9900,第二首|DEF|0|0", buildKugouTrackAddData(listOf(first, second)))
    }
}
