package me.bombom.api.v1.bomi.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import me.bombom.api.v1.common.exception.CIllegalArgumentException;
import me.bombom.api.v1.common.exception.ErrorDetail;
import org.junit.jupiter.api.Test;

class BomiAvifValidatorTest {

    private final BomiAvifValidator validator = new BomiAvifValidator();

    @Test
    void 타일로_나뉜_grid_AVIF는_주_이미지_크기로_검사해_통과한다() throws IOException {
        // given: 512×512 타일 ispe와 900×1230 grid ispe가 함께 있는 실제 파일
        byte[] content = readResource("/bomi/grid-900x1230.avif");

        // when & then
        assertThatCode(() -> validator.validate(content)).doesNotThrowAnyException();
    }

    @Test
    void 단일_이미지_AVIF는_통과한다() {
        // given
        byte[] content = AvifBytes.single(900, 1230).build();

        // when & then
        assertThatCode(() -> validator.validate(content)).doesNotThrowAnyException();
    }

    @Test
    void 아이템_id가_4바이트이고_속성_번호가_2바이트인_AVIF도_통과한다() {
        // given
        byte[] content = AvifBytes.single(900, 1230)
                .wideIds()
                .build();

        // when & then
        assertThatCode(() -> validator.validate(content)).doesNotThrowAnyException();
    }

    @Test
    void major_brand가_아니어도_compatible_brand에_avif가_있으면_통과한다() {
        // given
        byte[] content = AvifBytes.single(900, 1230)
                .brands("mif1", "miaf", "avif")
                .build();

        // when & then
        assertThatCode(() -> validator.validate(content)).doesNotThrowAnyException();
    }

    @Test
    void 크기가_딱_1MB이면_통과한다() {
        // given
        byte[] content = AvifBytes.single(900, 1230)
                .totalSize(BomiAvifValidator.MAX_FILE_SIZE)
                .build();

        // when & then
        assertThat(content).hasSize(BomiAvifValidator.MAX_FILE_SIZE);
        assertThatCode(() -> validator.validate(content)).doesNotThrowAnyException();
    }

    @Test
    void 크기가_1MB를_넘으면_거절한다() {
        // given
        byte[] content = AvifBytes.single(900, 1230)
                .totalSize(BomiAvifValidator.MAX_FILE_SIZE + 1)
                .build();

        // when & then
        assertInvalid(content, "이미지 파일은 1MB 이하여야 합니다");
    }

    @Test
    void 주_이미지_크기가_900x1230이_아니면_거절한다() {
        // given
        byte[] content = AvifBytes.single(1024, 1024).build();

        // when & then
        assertInvalid(content, "이미지 크기는 900×1230이어야 합니다");
    }

    @Test
    void 가로세로가_뒤바뀐_이미지는_거절한다() {
        // given
        byte[] content = AvifBytes.single(1230, 900).build();

        // when & then
        assertInvalid(content, "이미지 크기는 900×1230이어야 합니다");
    }

    @Test
    void 다른_아이템에만_900x1230_ispe가_있으면_거절한다() {
        // given: 주 이미지에는 ispe가 연결되지 않고, 다른 아이템에만 900×1230 ispe가 연결된 파일
        byte[] content = AvifBytes.single(900, 1230)
                .ispeOwnerItemId(2)
                .build();

        // when & then
        assertInvalid(content, "AVIF 주 이미지의 크기(ispe)를 찾을 수 없습니다");
    }

    @Test
    void 비어_있으면_거절한다() {
        // when & then
        assertInvalid(new byte[0], "이미지 파일이 비어 있습니다");
        assertInvalid(null, "이미지 파일이 비어 있습니다");
    }

    @Test
    void avif_brand가_없으면_거절한다() {
        // given
        byte[] content = AvifBytes.single(900, 1230)
                .brands("heic", "mif1", "heix")
                .build();

        // when & then
        assertInvalid(content, "AVIF 파일이 아닙니다(avif brand가 없습니다)");
    }

    @Test
    void PNG_바이트는_거절한다() {
        // given
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0, 0, 13, 'I', 'H', 'D', 'R'};

        // when & then
        assertThatThrownBy(() -> validator.validate(png))
                .isInstanceOf(CIllegalArgumentException.class)
                .extracting("errorDetail")
                .isEqualTo(ErrorDetail.INVALID_INPUT_VALUE);
    }

    @Test
    void 중간에_잘린_AVIF는_거절한다() throws IOException {
        // given
        byte[] content = Arrays.copyOf(readResource("/bomi/grid-900x1230.avif"), 500);

        // when & then
        assertInvalid(content, "AVIF 헤더가 손상되었습니다(박스 크기가 맞지 않습니다)");
    }

    @Test
    void ftyp_박스로_시작하지_않으면_거절한다() {
        // given
        byte[] content = AvifBytes.single(900, 1230)
                .withoutFtyp()
                .build();

        // when & then
        assertInvalid(content, "AVIF 파일이 아닙니다(ftyp 박스가 없습니다)");
    }

    private void assertInvalid(byte[] content, String reason) {
        assertThatThrownBy(() -> validator.validate(content))
                .isInstanceOf(CIllegalArgumentException.class)
                .satisfies(e -> {
                    CIllegalArgumentException exception = (CIllegalArgumentException) e;
                    assertThat(exception.getErrorDetail()).isEqualTo(ErrorDetail.INVALID_INPUT_VALUE);
                    assertThat(exception.getContext()).containsEntry("reason", reason);
                });
    }

    private byte[] readResource(String path) throws IOException {
        try (InputStream inputStream = getClass().getResourceAsStream(path)) {
            assertThat(inputStream).isNotNull();
            return inputStream.readAllBytes();
        }
    }

    /**
     * 검사기가 읽는 박스만 담은 최소 AVIF 헤더(ftyp, meta[pitm, iprp[ipco, ipma]], mdat)를 만든다.
     * ipco에는 pixi(1번)와 ispe(2번)를 두고, ipma로 ispe를 ispeOwnerItemId 아이템에 연결한다. 주 이미지 id는 1이다.
     */
    private static final class AvifBytes {

        private static final int PRIMARY_ITEM_ID = 1;

        private final int width;
        private final int height;
        private String[] brands = {"avif", "mif1", "miaf"};
        private boolean wideIds = false;
        private boolean hasFtyp = true;
        private int ispeOwnerItemId = PRIMARY_ITEM_ID;
        private Integer totalSize;

        private AvifBytes(int width, int height) {
            this.width = width;
            this.height = height;
        }

        static AvifBytes single(int width, int height) {
            return new AvifBytes(width, height);
        }

        AvifBytes brands(String... brands) {
            this.brands = brands;
            return this;
        }

        AvifBytes wideIds() {
            this.wideIds = true;
            return this;
        }

        AvifBytes withoutFtyp() {
            this.hasFtyp = false;
            return this;
        }

        AvifBytes ispeOwnerItemId(int itemId) {
            this.ispeOwnerItemId = itemId;
            return this;
        }

        AvifBytes totalSize(int totalSize) {
            this.totalSize = totalSize;
            return this;
        }

        byte[] build() {
            byte[] ftypPayload = concat(ascii(brands[0]), u32(0));
            for (int i = 1; i < brands.length; i++) {
                ftypPayload = concat(ftypPayload, ascii(brands[i]));
            }
            byte[] ftyp = box("ftyp", ftypPayload);
            int version = wideIds ? 1 : 0;
            byte[] pitm = fullBox("pitm", version, 0, wideIds ? u32(PRIMARY_ITEM_ID) : u16(PRIMARY_ITEM_ID));
            byte[] pixi = fullBox("pixi", 0, 0, new byte[] {3, 8, 8, 8});
            byte[] ispe = fullBox("ispe", 0, 0, concat(u32(width), u32(height)));
            byte[] ipco = box("ipco", concat(pixi, ispe));
            byte[] ipma = fullBox("ipma", version, wideIds ? 1 : 0, ipmaEntries());
            byte[] iprp = box("iprp", concat(ipco, ipma));
            byte[] hdlr = fullBox("hdlr", 0, 0, concat(u32(0), ascii("pict"), new byte[13]));
            byte[] meta = fullBox("meta", 0, 0, concat(hdlr, pitm, iprp));
            byte[] head = hasFtyp ? concat(ftyp, meta) : meta;
            byte[] mdat = box("mdat", new byte[] {0x12, 0x00, 0x0A});
            byte[] content = concat(head, mdat);
            if (totalSize == null) {
                return content;
            }
            int paddingSize = totalSize - content.length;
            return concat(content, box("free", new byte[paddingSize - 8]));
        }

        /**
         * 주 이미지(1)에는 pixi만, ispeOwnerItemId 아이템에는 pixi와 ispe를 연결한다. 맨 앞 비트는 essential 표시다.
         */
        private byte[] ipmaEntries() {
            if (ispeOwnerItemId == PRIMARY_ITEM_ID) {
                return concat(u32(1), entry(PRIMARY_ITEM_ID, 1, 2));
            }
            return concat(u32(2), entry(PRIMARY_ITEM_ID, 1), entry(ispeOwnerItemId, 1, 2));
        }

        private byte[] entry(int itemId, int... propertyIndexes) {
            byte[] result = concat(wideIds ? u32(itemId) : u16(itemId), new byte[] {(byte) propertyIndexes.length});
            for (int index : propertyIndexes) {
                result = concat(result, wideIds ? u16(0x8000 | index) : new byte[] {(byte) (0x80 | index)});
            }
            return result;
        }

        private static byte[] box(String type, byte[] payload) {
            return concat(u32(8 + payload.length), ascii(type), payload);
        }

        private static byte[] fullBox(String type, int version, int flags, byte[] payload) {
            byte[] versionAndFlags = {(byte) version, (byte) (flags >> 16), (byte) (flags >> 8), (byte) flags};
            return box(type, concat(versionAndFlags, payload));
        }

        private static byte[] u16(int value) {
            return ByteBuffer.allocate(2).putShort((short) value).array();
        }

        private static byte[] u32(int value) {
            return ByteBuffer.allocate(4).putInt(value).array();
        }

        private static byte[] ascii(String value) {
            return value.getBytes(StandardCharsets.US_ASCII);
        }

        private static byte[] concat(byte[]... parts) {
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            for (byte[] part : parts) {
                outputStream.writeBytes(part);
            }
            return outputStream.toByteArray();
        }
    }
}
