package me.bombom.api.v1.bomi.service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import me.bombom.api.v1.common.exception.CIllegalArgumentException;
import me.bombom.api.v1.common.exception.ErrorContextKeys;
import me.bombom.api.v1.common.exception.ErrorDetail;
import org.springframework.stereotype.Component;

/**
 * 봄이 레이어 이미지가 900×1230 AVIF인지 헤더(ISO BMFF 박스)만 읽어 확인한다. 이미지를 디코딩하지 않는다. 크기는 주 이미지(pitm)에 연결된(ipma) 속성(ipco) 중 ispe에서
 * 읽는다. grid AVIF는 타일마다 ispe가 따로 있어서, 아무 ispe나 읽으면 타일 크기(예: 512×512)를 잘못 보게 된다.
 */
@Component
public class BomiAvifValidator {

    public static final int WIDTH = 900;
    public static final int HEIGHT = 1230;
    public static final int MAX_FILE_SIZE = 1024 * 1024;

    private static final String AVIF_BRAND = "avif";
    private static final int BOX_HEADER_SIZE = 8;
    private static final int LARGE_BOX_HEADER_SIZE = 16;
    private static final int FULL_BOX_HEADER_SIZE = 4;
    private static final int FTYP_FIXED_SIZE = 8;
    private static final int NO_PROPERTY = 0;

    public void validate(byte[] content) {
        if (content == null || content.length == 0) {
            throw invalid("이미지 파일이 비어 있습니다");
        }
        if (content.length > MAX_FILE_SIZE) {
            throw invalid("이미지 파일은 1MB 이하여야 합니다")
                    .addContext("size", content.length)
                    .addContext("maxSize", MAX_FILE_SIZE);
        }
        List<Box> topLevelBoxes = readBoxes(content, 0, content.length);
        validateBrand(content, topLevelBoxes);
        Box meta = findBox(topLevelBoxes, "meta");
        ImageSize size = readPrimaryImageSize(content, meta);
        if (size.width() != WIDTH || size.height() != HEIGHT) {
            throw invalid("이미지 크기는 900×1230이어야 합니다")
                    .addContext("width", size.width())
                    .addContext("height", size.height());
        }
    }

    private void validateBrand(byte[] content, List<Box> topLevelBoxes) {
        Box ftyp = topLevelBoxes.getFirst();
        if (!ftyp.type().equals("ftyp")) {
            throw invalid("AVIF 파일이 아닙니다(ftyp 박스가 없습니다)");
        }
        // major_brand(4) minor_version(4) 뒤로 compatible_brands가 4바이트씩 이어진다
        requireLength(ftyp, FTYP_FIXED_SIZE);
        if (readType(content, ftyp.start()).equals(AVIF_BRAND)) {
            return;
        }
        for (int offset = ftyp.start() + FTYP_FIXED_SIZE; offset + 4 <= ftyp.end(); offset += 4) {
            if (readType(content, offset).equals(AVIF_BRAND)) {
                return;
            }
        }
        throw invalid("AVIF 파일이 아닙니다(avif brand가 없습니다)");
    }

    private ImageSize readPrimaryImageSize(byte[] content, Box meta) {
        List<Box> metaChildren = readBoxes(content, meta.start() + FULL_BOX_HEADER_SIZE, meta.end());
        long primaryItemId = readPrimaryItemId(content, findBox(metaChildren, "pitm"));
        List<Box> iprpChildren = readChildren(content, findBox(metaChildren, "iprp"));
        List<Box> properties = readChildren(content, findBox(iprpChildren, "ipco"));
        for (int propertyIndex : readPropertyIndexes(content, iprpChildren, primaryItemId)) {
            if (propertyIndex == NO_PROPERTY || propertyIndex > properties.size()) {
                continue;
            }
            Box property = properties.get(propertyIndex - 1);
            if (property.type().equals("ispe")) {
                requireLength(property, FULL_BOX_HEADER_SIZE + 8);
                long width = readUnsigned(content, property.start() + FULL_BOX_HEADER_SIZE, 4);
                long height = readUnsigned(content, property.start() + FULL_BOX_HEADER_SIZE + 4, 4);
                return new ImageSize(width, height);
            }
        }
        throw invalid("AVIF 주 이미지의 크기(ispe)를 찾을 수 없습니다");
    }

    private long readPrimaryItemId(byte[] content, Box pitm) {
        int version = readVersion(content, pitm);
        int idSize = version == 0 ? 2 : 4;
        requireLength(pitm, FULL_BOX_HEADER_SIZE + idSize);
        return readUnsigned(content, pitm.start() + FULL_BOX_HEADER_SIZE, idSize);
    }

    /**
     * ipma에서 주 이미지에 연결된 ipco 속성 번호(1부터, 0은 연결 없음)를 읽는다. ipma는 여러 개일 수 있다.
     */
    private List<Integer> readPropertyIndexes(byte[] content, List<Box> iprpChildren, long primaryItemId) {
        List<Integer> indexes = new ArrayList<>();
        for (Box ipma : iprpChildren) {
            if (!ipma.type().equals("ipma")) {
                continue;
            }
            int version = readVersion(content, ipma);
            boolean hasLargeIndex = (readUnsigned(content, ipma.start() + 1, 3) & 1) == 1;
            int itemIdSize = version < 1 ? 2 : 4;
            int indexSize = hasLargeIndex ? 2 : 1;
            int offset = ipma.start() + FULL_BOX_HEADER_SIZE;
            long entryCount = readUnsigned(content, offset, 4, ipma.end());
            offset += 4;
            for (long entry = 0; entry < entryCount; entry++) {
                long itemId = readUnsigned(content, offset, itemIdSize, ipma.end());
                offset += itemIdSize;
                int associationCount = (int) readUnsigned(content, offset, 1, ipma.end());
                offset += 1;
                for (int association = 0; association < associationCount; association++) {
                    long value = readUnsigned(content, offset, indexSize, ipma.end());
                    offset += indexSize;
                    if (itemId == primaryItemId) {
                        // 맨 앞 1비트는 essential 표시라서 뺀다
                        indexes.add((int) (hasLargeIndex ? value & 0x7FFF : value & 0x7F));
                    }
                }
            }
        }
        return indexes;
    }

    private List<Box> readChildren(byte[] content, Box parent) {
        return readBoxes(content, parent.start(), parent.end());
    }

    private List<Box> readBoxes(byte[] content, int from, int to) {
        List<Box> boxes = new ArrayList<>();
        int offset = from;
        while (offset < to) {
            long size = readUnsigned(content, offset, 4, to);
            String type = readType(content, offset + 4, to);
            int headerSize = BOX_HEADER_SIZE;
            if (size == 1) {
                size = readUnsigned(content, offset + BOX_HEADER_SIZE, 8, to);
                headerSize = LARGE_BOX_HEADER_SIZE;
            } else if (size == 0) {
                size = to - offset;
            }
            if (size < headerSize || size > to - offset) {
                throw invalid("AVIF 헤더가 손상되었습니다(박스 크기가 맞지 않습니다)")
                        .addContext("boxType", type);
            }
            boxes.add(new Box(type, offset + headerSize, (int) (offset + size)));
            offset += (int) size;
        }
        if (boxes.isEmpty()) {
            throw invalid("AVIF 헤더가 손상되었습니다(박스가 없습니다)");
        }
        return boxes;
    }

    private Box findBox(List<Box> boxes, String type) {
        return boxes.stream()
                .filter(box -> box.type().equals(type))
                .findFirst()
                .orElseThrow(() -> invalid("AVIF 헤더에 필요한 박스가 없습니다")
                        .addContext("boxType", type));
    }

    private int readVersion(byte[] content, Box fullBox) {
        requireLength(fullBox, FULL_BOX_HEADER_SIZE);
        return content[fullBox.start()] & 0xFF;
    }

    private void requireLength(Box box, int length) {
        if (box.end() - box.start() < length) {
            throw invalid("AVIF 헤더가 손상되었습니다(박스 내용이 짧습니다)")
                    .addContext("boxType", box.type());
        }
    }

    private String readType(byte[] content, int offset) {
        return readType(content, offset, content.length);
    }

    private String readType(byte[] content, int offset, int limit) {
        requireBytes(offset, 4, limit);
        return new String(content, offset, 4, StandardCharsets.ISO_8859_1);
    }

    private long readUnsigned(byte[] content, int offset, int length) {
        return readUnsigned(content, offset, length, content.length);
    }

    private long readUnsigned(byte[] content, int offset, int length, int limit) {
        requireBytes(offset, length, limit);
        long value = 0;
        for (int i = 0; i < length; i++) {
            value = (value << 8) | (content[offset + i] & 0xFF);
        }
        return value;
    }

    private void requireBytes(int offset, int length, int limit) {
        if (offset < 0 || offset + length > limit) {
            throw invalid("AVIF 헤더가 손상되었습니다(파일이 중간에 끝났습니다)");
        }
    }

    private CIllegalArgumentException invalid(String reason) {
        return new CIllegalArgumentException(ErrorDetail.INVALID_INPUT_VALUE)
                .addContext(ErrorContextKeys.OPERATION, "validateBomiAvif")
                .addContext(ErrorContextKeys.REASON, reason);
    }

    /**
     * ISO BMFF 박스. start는 헤더 다음(내용 시작), end는 박스 끝(배타)이다.
     */
    private record Box(String type, int start, int end) {
    }

    private record ImageSize(long width, long height) {
    }
}
