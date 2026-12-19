package com.hyunsu.springboot.board;

import com.hyunsu.springboot.member.domain.model.entity.Member;
import com.hyunsu.springboot.support.IntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BoardIntegrationTest extends IntegrationTest {

    private Member writer;
    private Member other;
    private Member admin;

    @BeforeEach
    void setUp() {
        writer = createMember("writer");
        other = createMember("other");
        admin = createAdmin("admin");
    }

    private static String body(String category, String title, String content) {
        return "{\"category\":\"%s\",\"title\":\"%s\",\"content\":\"%s\"}".formatted(category, title, content);
    }

    private ResultActions write(Member member, String category, String title, String content) throws Exception {
        return mockMvc.perform(as(member, json(post("/api/posts"), body(category, title, content))));
    }

    /** 글을 만들고, 작성 시각을 minutesAgo분 전으로 맞춘다 (정렬을 결정적으로 검증하기 위함) */
    private long createPost(Member member, String category, String title, String content, int minutesAgo) throws Exception {
        String response = write(member, category, title, content)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(response, "$.data.id")).longValue();
        jdbcTemplate.update("UPDATE post SET created_at = DATEADD(MINUTE, ?, TIMESTAMP '2026-01-01 12:00:00') WHERE id = ?",
                -minutesAgo, id);
        return id;
    }

    private long createComment(Member member, long postId, String content) throws Exception {
        String response = mockMvc.perform(as(member, json(post("/api/posts/" + postId + "/comments"),
                "{\"content\":\"" + content + "\"}"))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.data.id")).longValue();
    }

    private List<String> titles(String query) throws Exception {
        return JsonPath.read(mockMvc.perform(as(writer, get("/api/posts" + query)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.data.content[*].title");
    }

    @Test
    @DisplayName("작성한 글을 상세에서 볼 수 있고, 내 글 여부가 보는 사람에 따라 다르다")
    void writeAndRead() throws Exception {
        long id = createPost(writer, "FREE", "제목", "내용", 0);

        mockMvc.perform(as(writer, get("/api/posts/" + id)))
                .andExpect(jsonPath("$.data.title").value("제목"))
                .andExpect(jsonPath("$.data.categoryName").value("자유"))
                .andExpect(jsonPath("$.data.authorUsername").value("writer"))
                .andExpect(jsonPath("$.data.mine").value(true));
        mockMvc.perform(as(other, get("/api/posts/" + id))).andExpect(jsonPath("$.data.mine").value(false));
    }

    @Test
    @DisplayName("조회수는 상세를 볼 때마다 늘고, 수정 화면용 조회에서는 늘지 않는다")
    void viewCount() throws Exception {
        long id = createPost(writer, "FREE", "제목", "내용", 0);

        mockMvc.perform(as(writer, get("/api/posts/" + id))).andExpect(jsonPath("$.data.viewCount").value(1));
        mockMvc.perform(as(writer, get("/api/posts/" + id).param("increaseView", "false")))
                .andExpect(jsonPath("$.data.viewCount").value(1));
        mockMvc.perform(as(writer, get("/api/posts/" + id))).andExpect(jsonPath("$.data.viewCount").value(2));
    }

    @Test
    @DisplayName("공지는 관리자만 작성할 수 있고, 구분 선택지에도 관리자에게만 나온다")
    void noticeIsAdminOnly() throws Exception {
        write(writer, "NOTICE", "공지", "내용").andExpect(status().isForbidden());
        write(admin, "NOTICE", "공지", "내용").andExpect(status().isOk());

        mockMvc.perform(as(writer, get("/api/posts/categories")))
                .andExpect(jsonPath("$.data[*].code", contains("FREE", "QNA")));
        mockMvc.perform(as(admin, get("/api/posts/categories")))
                .andExpect(jsonPath("$.data[*].code", contains("NOTICE", "FREE", "QNA")));
    }

    @Test
    @DisplayName("일반 글을 수정하면서 공지로 바꿀 수 없다")
    void cannotPromoteToNotice() throws Exception {
        long id = createPost(writer, "FREE", "제목", "내용", 0);

        mockMvc.perform(as(writer, json(put("/api/posts/" + id), body("NOTICE", "제목", "내용"))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("수정과 삭제는 작성자만 할 수 있다 (관리자도 불가)")
    void onlyOwnerCanModify() throws Exception {
        long id = createPost(writer, "FREE", "제목", "내용", 0);

        for (Member member : List.of(other, admin)) {
            mockMvc.perform(as(member, json(put("/api/posts/" + id), body("FREE", "변조", "변조"))))
                    .andExpect(status().isForbidden());
            mockMvc.perform(as(member, delete("/api/posts/" + id))).andExpect(status().isForbidden());
        }
        mockMvc.perform(as(writer, json(put("/api/posts/" + id), body("QNA", "새 제목", "새 내용"))))
                .andExpect(status().isOk());

        assertThat(titles("")).containsExactly("새 제목");
    }

    @Test
    @DisplayName("글을 삭제하면 목록/상세에서 사라지고 댓글도 함께 삭제된다")
    void deletePost() throws Exception {
        long id = createPost(writer, "FREE", "제목", "내용", 0);
        createComment(other, id, "댓글");

        mockMvc.perform(as(writer, delete("/api/posts/" + id))).andExpect(status().isOk());

        assertThat(titles("")).isEmpty();
        mockMvc.perform(as(writer, get("/api/posts/" + id))).andExpect(status().isNotFound());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM comment WHERE deleted_at IS NULL", Integer.class)).isZero();
        mockMvc.perform(as(writer, json(post("/api/posts/" + id + "/comments"), "{\"content\":\"댓글\"}")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("댓글은 작성 순으로 보이고, 본인 댓글만 해당 게시글 주소로 삭제할 수 있다")
    void comments() throws Exception {
        long id = createPost(writer, "FREE", "제목", "내용", 0);
        long anotherPost = createPost(writer, "FREE", "다른 글", "내용", 1);
        long first = createComment(other, id, "첫째");
        createComment(writer, id, "둘째");

        mockMvc.perform(as(writer, delete("/api/posts/" + id + "/comments/" + first))).andExpect(status().isForbidden());
        mockMvc.perform(as(other, delete("/api/posts/" + anotherPost + "/comments/" + first)))
                .andExpect(status().isNotFound());
        mockMvc.perform(as(writer, get("/api/posts/" + id)))
                .andExpect(jsonPath("$.data.comments[*].content", contains("첫째", "둘째")))
                .andExpect(jsonPath("$.data.comments[*].mine", contains(false, true)));

        mockMvc.perform(as(other, delete("/api/posts/" + id + "/comments/" + first))).andExpect(status().isOk());
        mockMvc.perform(as(writer, get("/api/posts").param("keyword", "제목")))
                .andExpect(jsonPath("$.data.content[0].commentCount").value(1));
    }

    @Test
    @DisplayName("설정한 개수만큼 최신 공지만 상단에 고정되고, 나머지 공지는 날짜순에 섞인다")
    void pinnedNoticeCountFollowsConfig() throws Exception {
        createPost(admin, "NOTICE", "공지-옛날", "내용", 40);
        createPost(admin, "NOTICE", "공지-중간", "내용", 30);
        createPost(admin, "NOTICE", "공지-최신", "내용", 20);
        createPost(writer, "FREE", "글-최신", "내용", 10);
        createPost(writer, "FREE", "글-중간", "내용", 35);

        assertThat(titles("")).containsExactly("공지-최신", "공지-중간", "공지-옛날", "글-최신", "글-중간");

        setNoticeMaxCount(1);
        assertThat(titles("")).containsExactly("공지-최신", "글-최신", "공지-중간", "글-중간", "공지-옛날");

        setNoticeMaxCount(0);
        assertThat(titles("")).containsExactly("글-최신", "공지-최신", "공지-중간", "글-중간", "공지-옛날");
    }

    private void setNoticeMaxCount(int count) {
        jdbcTemplate.update("UPDATE system_config_item SET value = ? WHERE config_key = 'NOTICE_MAX_COUNT'", String.valueOf(count));
    }

    @Test
    @DisplayName("삭제된 공지는 고정 개수를 차지하지 않는다")
    void deletedNoticeDoesNotTakeSlot() throws Exception {
        setNoticeMaxCount(1);
        createPost(admin, "NOTICE", "공지-유지", "내용", 30);
        long removed = createPost(admin, "NOTICE", "공지-삭제", "내용", 20);
        createPost(writer, "FREE", "글", "내용", 10);
        mockMvc.perform(as(admin, delete("/api/posts/" + removed))).andExpect(status().isOk());

        assertThat(titles("")).containsExactly("공지-유지", "글");
    }

    @Test
    @DisplayName("검색 대상(제목/내용/제목+내용/작성자)과 구분으로 거를 수 있다")
    void search() throws Exception {
        createPost(writer, "FREE", "apple", "pie", 1);
        createPost(writer, "QNA", "banana", "Apple", 2);
        createPost(other, "FREE", "cherry", "cake", 3);

        assertThat(titles("?searchType=TITLE&keyword=APPLE")).containsExactly("apple");
        assertThat(titles("?searchType=CONTENT&keyword=apple")).containsExactly("banana");
        assertThat(titles("?keyword=apple")).containsExactly("apple", "banana");
        assertThat(titles("?searchType=AUTHOR&keyword=other")).containsExactly("cherry");
        assertThat(titles("?categoryCode=QNA")).containsExactly("banana");
    }

    @Test
    @DisplayName("페이지 크기대로 나뉘고, 선택지는 관리자 설정값을 따른다")
    void paging() throws Exception {
        for (int i = 1; i <= 3; i++) createPost(writer, "FREE", "글" + i, "내용", i);

        assertThat(titles("?size=2&page=0")).containsExactly("글1", "글2");
        assertThat(titles("?size=2&page=1")).containsExactly("글3");
        mockMvc.perform(as(writer, get("/api/posts?size=2"))).andExpect(jsonPath("$.data.totalElements").value(3));

        jdbcTemplate.update("UPDATE system_config_item SET value = '5,25' WHERE config_key = 'POST_PAGE_SIZE_OPTIONS'");
        mockMvc.perform(as(writer, get("/api/posts/page-size-options"))).andExpect(jsonPath("$.data", contains(5, 25)));
    }

    @Test
    @DisplayName("입력값이 잘못되면 400, 로그인하지 않으면 401이다")
    void invalidRequests() throws Exception {
        write(writer, "FREE", " ", "내용").andExpect(status().isBadRequest());
        write(writer, "FREE", "가".repeat(201), "내용").andExpect(status().isBadRequest());
        write(writer, "UNKNOWN", "제목", "내용").andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/posts")).andExpect(status().isUnauthorized());
        mockMvc.perform(json(post("/api/posts"), body("FREE", "제목", "내용"))).andExpect(status().isUnauthorized());
    }
}
