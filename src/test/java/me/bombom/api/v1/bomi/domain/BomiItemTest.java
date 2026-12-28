package me.bombom.api.v1.bomi.domain;

import static org.assertj.core.api.SoftAssertions.assertSoftly;

import org.junit.jupiter.api.Test;

class BomiItemTest {

    @Test
    void 공개_여부와_표시_순서를_주지_않으면_공개이고_0이다() {
        // when
        BomiItem item = BomiItem.builder()
                .name("연두 스웨터")
                .slot(BomiSlot.TOP)
                .isBasic(true)
                .isDefault(true)
                .build();

        // then
        assertSoftly(softly -> {
            softly.assertThat(item.isVisible()).isTrue();
            softly.assertThat(item.getDisplayOrder()).isZero();
        });
    }

    @Test
    void 이름을_바꾸고_공개_여부를_바꾼다() {
        // given
        BomiItem item = BomiItem.builder()
                .name("연두 스웨터")
                .slot(BomiSlot.TOP)
                .isBasic(true)
                .isDefault(false)
                .isVisible(true)
                .displayOrder(3)
                .build();

        // when
        item.rename("초록 스웨터");
        item.changeVisibility(false);

        // then
        assertSoftly(softly -> {
            softly.assertThat(item.getName()).isEqualTo("초록 스웨터");
            softly.assertThat(item.isVisible()).isFalse();
            softly.assertThat(item.getDisplayOrder()).isEqualTo(3);
        });
    }
}
