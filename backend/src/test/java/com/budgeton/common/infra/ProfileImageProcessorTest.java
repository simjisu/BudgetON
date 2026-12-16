package com.budgeton.common.infra;

import static com.budgeton.common.infra.TestImages.BLUE;
import static com.budgeton.common.infra.TestImages.GREEN;
import static com.budgeton.common.infra.TestImages.RED;
import static com.budgeton.common.infra.TestImages.YELLOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

// USR-04 사진 처리: 형식·크기 검사, EXIF 방향, 가운데 정사각형, 400×400 JPG
class ProfileImageProcessorTest {

	ProfileImageProcessor processor = new ProfileImageProcessor();

	BufferedImage decode(byte[] jpeg) {
		try {
			assertThat(jpeg[0]).isEqualTo((byte) 0xFF);
			assertThat(jpeg[1]).isEqualTo((byte) 0xD8);
			return ImageIO.read(new ByteArrayInputStream(jpeg));
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

	/** JPG는 손실 압축이라 색이 조금 달라진다 */
	static void assertColor(BufferedImage image, int x, int y, int expectedRgb) {
		int actual = image.getRGB(x, y) & 0xFFFFFF;
		int distance = Math.abs(((actual >> 16) & 0xFF) - ((expectedRgb >> 16) & 0xFF))
				+ Math.abs(((actual >> 8) & 0xFF) - ((expectedRgb >> 8) & 0xFF))
				+ Math.abs((actual & 0xFF) - (expectedRgb & 0xFF));
		assertThat(distance).as("(%d,%d) 색 %06X 기대 %06X", x, y, actual, expectedRgb).isLessThan(60);
	}

	static void assertQuadrants(BufferedImage image, int topLeft, int topRight, int bottomLeft, int bottomRight) {
		assertThat(image.getWidth()).isEqualTo(400);
		assertThat(image.getHeight()).isEqualTo(400);
		assertColor(image, 50, 50, topLeft);
		assertColor(image, 350, 50, topRight);
		assertColor(image, 50, 350, bottomLeft);
		assertColor(image, 350, 350, bottomRight);
	}

	void assertInvalid(byte[] data) {
		assertThatThrownBy(() -> processor.process(data)).isInstanceOf(BusinessException.class)
				.extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(ErrorCode.INVALID_IMAGE);
	}

	// ---- 형식·크기 검사 ----

	@ParameterizedTest
	@ValueSource(strings = {"jpg", "png"})
	void JPG와_PNG를_400x400_JPG로_바꾼다(String format) {
		byte[] output = processor.process(TestImages.encode(TestImages.quadrants(500), format));

		assertQuadrants(decode(output), RED, GREEN, BLUE, YELLOW);
	}

	@Test
	void WEBP도_400x400_JPG로_바꾼다() {
		BufferedImage image = decode(processor.process(TestImages.webp(64, 64, BLUE)));

		assertThat(image.getWidth()).isEqualTo(400);
		assertThat(image.getHeight()).isEqualTo(400);
		assertColor(image, 200, 200, BLUE);
	}

	@Test
	void 빈_파일과_null은_INVALID_IMAGE() {
		assertInvalid(new byte[0]);
		assertInvalid(null);
	}

	@Test
	void 글자_파일은_확장자와_상관없이_INVALID_IMAGE() {
		assertInvalid("이건 사진이 아니에요 photo.jpg".getBytes());
	}

	@ParameterizedTest
	@ValueSource(strings = {"gif", "bmp"})
	void JPG_PNG_WEBP가_아닌_그림은_INVALID_IMAGE(String format) {
		assertInvalid(TestImages.encode(TestImages.quadrants(50), format));
	}

	@Test
	void 앞부분만_JPG인_깨진_파일은_INVALID_IMAGE() {
		byte[] data = new byte[2000];
		data[0] = (byte) 0xFF;
		data[1] = (byte) 0xD8;
		data[2] = (byte) 0xFF;
		for (int i = 3; i < data.length; i++) {
			data[i] = (byte) (i * 31);
		}
		assertInvalid(data);
	}

	@Test
	void 중간이_잘린_PNG는_INVALID_IMAGE() {
		byte[] png = TestImages.encode(TestImages.quadrants(300), "png");
		assertInvalid(java.util.Arrays.copyOf(png, png.length / 2));
	}

	@Test
	void 사진이_10MiB를_넘으면_INVALID_IMAGE() {
		byte[] png = TestImages.encode(TestImages.quadrants(50), "png");
		byte[] big = java.util.Arrays.copyOf(png, 10 * 1024 * 1024 + 1);
		assertInvalid(big);
	}

	// ---- 가운데 정사각형 · 크기 ----

	@Test
	void 가로로_긴_사진은_가운데_정사각형만_남긴다() {
		BufferedImage wide = new BufferedImage(900, 300, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = wide.createGraphics();
		g.setColor(new Color(RED));
		g.fillRect(0, 0, 300, 300);
		g.setColor(new Color(GREEN));
		g.fillRect(300, 0, 300, 300);
		g.setColor(new Color(BLUE));
		g.fillRect(600, 0, 300, 300);
		g.dispose();

		BufferedImage image = decode(processor.process(TestImages.encode(wide, "png")));

		assertQuadrants(image, GREEN, GREEN, GREEN, GREEN);
	}

	@Test
	void 세로로_긴_사진도_가운데_정사각형만_남긴다() {
		BufferedImage tall = new BufferedImage(300, 900, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = tall.createGraphics();
		g.setColor(new Color(RED));
		g.fillRect(0, 0, 300, 300);
		g.setColor(new Color(GREEN));
		g.fillRect(0, 300, 300, 300);
		g.setColor(new Color(BLUE));
		g.fillRect(0, 600, 300, 300);
		g.dispose();

		BufferedImage image = decode(processor.process(TestImages.encode(tall, "png")));

		assertQuadrants(image, GREEN, GREEN, GREEN, GREEN);
	}

	@Test
	void 작은_사진도_400x400으로_맞춘다() {
		BufferedImage image = decode(processor.process(TestImages.encode(TestImages.quadrants(40), "png")));

		assertQuadrants(image, RED, GREEN, BLUE, YELLOW);
	}

	@Test
	void 아주_큰_사진은_줄여서_읽어도_같은_결과() {
		byte[] jpg = TestImages.encode(TestImages.quadrants(3000), "jpg");

		assertQuadrants(decode(processor.process(jpg)), RED, GREEN, BLUE, YELLOW);
	}

	// ---- 투명 · CMYK ----

	@Test
	void 투명한_부분은_흰색으로_채운다() {
		BufferedImage transparent = TestImages.solid(100, 100, BufferedImage.TYPE_INT_ARGB, 0x00000000);

		BufferedImage image = decode(processor.process(TestImages.encode(transparent, "png")));

		assertColor(image, 200, 200, 0xFFFFFF);
		assertColor(image, 10, 10, 0xFFFFFF);
	}

	@Test
	void 반투명한_빨강은_흰색과_섞인다() {
		BufferedImage half = TestImages.solid(100, 100, BufferedImage.TYPE_INT_ARGB, 0x80FF0000);

		BufferedImage image = decode(processor.process(TestImages.encode(half, "png")));

		assertColor(image, 200, 200, 0xFF7F7F);
	}

	@Test
	void CMYK_JPG도_읽는다() {
		BufferedImage image = decode(processor.process(TestImages.cmykJpeg(64)));

		assertThat(image.getWidth()).isEqualTo(400);
		assertThat(image.getHeight()).isEqualTo(400);
	}

	// ---- EXIF 방향 ----

	@Test
	void EXIF_방향이_1이거나_없으면_그대로() {
		byte[] jpg = TestImages.encode(TestImages.quadrants(200), "jpg");

		assertQuadrants(decode(processor.process(TestImages.withExifOrientation(jpg, 1))), RED, GREEN, BLUE, YELLOW);
		assertQuadrants(decode(processor.process(jpg)), RED, GREEN, BLUE, YELLOW);
	}

	/** 저장된 그림의 왼쪽 위(R)·오른쪽 위(G)·왼쪽 아래(B)·오른쪽 아래(Y)가 방향 값에 따라 화면에서 어디로 가는지 */
	@ParameterizedTest
	@ValueSource(ints = {2, 3, 4, 5, 6, 7, 8})
	void EXIF_방향대로_바로_세운다(int orientation) {
		int[][] expected = {
				{}, {}, // 0, 1
				{GREEN, RED, YELLOW, BLUE}, // 2 좌우 뒤집기
				{YELLOW, BLUE, GREEN, RED}, // 3 180도
				{BLUE, YELLOW, RED, GREEN}, // 4 위아래 뒤집기
				{RED, BLUE, GREEN, YELLOW}, // 5 대각선 뒤집기
				{BLUE, RED, YELLOW, GREEN}, // 6 시계 방향 90도
				{YELLOW, GREEN, BLUE, RED}, // 7 반대 대각선 뒤집기
				{GREEN, YELLOW, RED, BLUE}, // 8 반시계 방향 90도
		};
		byte[] jpg = TestImages.withExifOrientation(TestImages.encode(TestImages.quadrants(200), "jpg"), orientation);

		BufferedImage image = decode(processor.process(jpg));

		int[] e = expected[orientation];
		assertQuadrants(image, e[0], e[1], e[2], e[3]);
	}

	@Test
	void 직사각형_사진도_방향을_먼저_세운_뒤_가운데를_자른다() {
		// 저장된 그림: 위 절반 빨강·아래 절반 파랑인 600x200. 방향 6(시계 90도)이면 화면에서는 200x600: 왼쪽 파랑·오른쪽 빨강
		BufferedImage stored = new BufferedImage(600, 200, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = stored.createGraphics();
		g.setColor(new Color(RED));
		g.fillRect(0, 0, 600, 100);
		g.setColor(new Color(BLUE));
		g.fillRect(0, 100, 600, 100);
		g.dispose();
		byte[] jpg = TestImages.withExifOrientation(TestImages.encode(stored, "jpg"), 6);

		BufferedImage image = decode(processor.process(jpg));

		assertQuadrants(image, BLUE, RED, BLUE, RED);
	}

	// ---- 픽셀 상한 2,500만 ----

	@Test
	void 픽셀_상한_2500만_화소_딱_맞는_사진은_받는다() {
		BufferedImage gray = new BufferedImage(5000, 5000, BufferedImage.TYPE_BYTE_GRAY);

		BufferedImage image = decode(processor.process(TestImages.encode(gray, "png")));

		assertThat(image.getWidth()).isEqualTo(400);
	}

	@Test
	void 픽셀_상한을_1화소라도_넘으면_INVALID_IMAGE() {
		BufferedImage gray = new BufferedImage(5001, 5000, BufferedImage.TYPE_BYTE_GRAY);

		assertInvalid(TestImages.encode(gray, "png"));
	}

	@Test
	void 크기만_큰_가짜_PNG는_그림을_읽기_전에_거절한다() {
		long started = System.nanoTime();

		assertInvalid(TestImages.pngHeaderOnly(30_000, 30_000));

		assertThat((System.nanoTime() - started) / 1_000_000).isLessThan(2_000);
	}

	// ---- 움직이는 WebP ----

	@Test
	void 움직이는_WEBP는_첫_프레임만_쓴다() {
		byte[] animated = TestImages.animatedWebp(16, 16, RED, BLUE);

		BufferedImage image = decode(processor.process(animated));

		assertThat(image.getWidth()).isEqualTo(400);
		assertColor(image, 200, 200, RED);
	}

	@Test
	void 시험용_움직이는_WEBP는_실제로_프레임이_둘이고_둘째는_파랑이다() throws IOException {
		byte[] animated = TestImages.animatedWebp(16, 16, RED, BLUE);

		try (var input = ImageIO.createImageInputStream(new ByteArrayInputStream(animated))) {
			ImageReader reader = ImageIO.getImageReaders(input).next();
			reader.setInput(input);
			assertThat(reader.getNumImages(true)).isEqualTo(2);
			assertColor(reader.read(0), 8, 8, RED);
			assertColor(reader.read(1), 8, 8, BLUE);
			reader.dispose();
		}
	}

	@Test
	void 가로로_긴_WEBP도_가운데만_쓴다() {
		BufferedImage image = decode(processor.process(TestImages.webp(900, 300, GREEN)));

		assertQuadrants(image, GREEN, GREEN, GREEN, GREEN);
	}

	@Test
	void 가늘고_긴_사진도_가운데_정사각형만_읽는다() {
		BufferedImage thin = new BufferedImage(700, 35_000, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = thin.createGraphics();
		g.setColor(new Color(BLUE));
		g.fillRect(0, 0, 700, 35_000);
		g.dispose();

		assertQuadrants(decode(processor.process(TestImages.encode(thin, "png"))), BLUE, BLUE, BLUE, BLUE);
	}
}
