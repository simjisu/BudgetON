package com.budgeton.common.infra;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.drew.imaging.ImageMetadataReader;
import com.drew.metadata.Metadata;
import com.drew.metadata.exif.ExifIFD0Directory;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.stereotype.Component;

/**
 * USR-04 프로필 사진 처리. JPG·PNG·WEBP를 읽어 EXIF 방향대로 바로 세우고, 가운데 정사각형으로 잘라 400×400 JPG로 만든다.
 * 투명한 부분은 흰색이다. 움직이는 WEBP는 첫 프레임만 쓴다. 형식은 확장자가 아니라 파일 내용으로 가린다.
 * 모든 거절은 INVALID_IMAGE이다.
 */
@Component
public class ProfileImageProcessor {

	public static final int SIZE = 400;
	public static final int MAX_BYTES = 10 * 1024 * 1024;
	/** 2,500만 화소. 읽기 전에 그림 머리글의 가로×세로로 확인한다 */
	public static final long MAX_PIXELS = 25_000_000L;
	private static final float JPEG_QUALITY = 0.85f;
	/** 이보다 큰 사진은 줄여서 읽어 메모리를 아낀다(줄인 변이 이 값 이상 남는다) */
	private static final int READ_MIN_SIDE = SIZE * 2;

	public byte[] process(byte[] data) {
		if (data == null || data.length == 0 || data.length > MAX_BYTES || !isSupportedSignature(data)) {
			throw invalid();
		}
		try {
			BufferedImage image = read(data);
			BufferedImage square = centerSquare(image);
			BufferedImage upright = toWhiteCanvas(square, orientationOf(data));
			return encode(scaleTo(upright));
		} catch (BusinessException e) {
			throw e;
		} catch (IOException | RuntimeException e) {
			throw invalid();
		}
	}

	/** 파일 맨 앞의 표식이 JPG·PNG·WEBP 중 하나인지 */
	private static boolean isSupportedSignature(byte[] d) {
		boolean jpeg = d.length > 3 && (d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xD8 && (d[2] & 0xFF) == 0xFF;
		boolean png = d.length > 8 && (d[0] & 0xFF) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G'
				&& d[4] == 0x0D && d[5] == 0x0A && d[6] == 0x1A && d[7] == 0x0A;
		boolean webp = d.length > 12 && d[0] == 'R' && d[1] == 'I' && d[2] == 'F' && d[3] == 'F' && d[8] == 'W'
				&& d[9] == 'E' && d[10] == 'B' && d[11] == 'P';
		return jpeg || png || webp;
	}

	/** 첫 장(첫 프레임)의 가운데 정사각형만 읽는다. 가로×세로는 그림을 읽기 전에 확인한다 */
	private static BufferedImage read(byte[] data) throws IOException {
		try (ImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(data))) {
			Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
			if (!readers.hasNext()) {
				throw invalid();
			}
			ImageReader reader = readers.next();
			try {
				reader.setInput(input, true, true);
				int width = reader.getWidth(0);
				int height = reader.getHeight(0);
				if (width <= 0 || height <= 0 || (long) width * height > MAX_PIXELS) {
					throw invalid();
				}
				// 가운데 정사각형 부분만, 크면 줄여서 읽는다(가늘고 긴 사진도 메모리를 적게 쓴다)
				int side = Math.min(width, height);
				ImageReadParam param = reader.getDefaultReadParam();
				param.setSourceRegion(new Rectangle((width - side) / 2, (height - side) / 2, side, side));
				int step = side / READ_MIN_SIDE;
				if (step > 1) {
					param.setSourceSubsampling(step, step, 0, 0);
				}
				return reader.read(0, param);
			} finally {
				reader.dispose();
			}
		}
	}

	/** 읽는 쪽이 영역 지정을 무시해도 정사각형이 되게 한다 */
	private static BufferedImage centerSquare(BufferedImage image) {
		int side = Math.min(image.getWidth(), image.getHeight());
		return image.getSubimage((image.getWidth() - side) / 2, (image.getHeight() - side) / 2, side, side);
	}

	/** EXIF 방향(1~8). 없거나 읽을 수 없으면 1(그대로) */
	private static int orientationOf(byte[] data) {
		try {
			Metadata metadata = ImageMetadataReader.readMetadata(new ByteArrayInputStream(data));
			ExifIFD0Directory directory = metadata.getFirstDirectoryOfType(ExifIFD0Directory.class);
			if (directory != null && directory.containsTag(ExifIFD0Directory.TAG_ORIENTATION)) {
				int value = directory.getInt(ExifIFD0Directory.TAG_ORIENTATION);
				return value >= 1 && value <= 8 ? value : 1;
			}
		} catch (Exception e) {
			// 방향 정보가 깨져 있어도 사진 자체는 쓸 수 있다
		}
		return 1;
	}

	/** 흰 바탕의 RGB 그림에 방향을 바로 세워 옮겨 그린다(투명한 부분이 흰색이 된다). 정사각형이라 크기는 그대로다 */
	private static BufferedImage toWhiteCanvas(BufferedImage square, int orientation) {
		int s = square.getWidth();
		BufferedImage canvas = new BufferedImage(s, s, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = canvas.createGraphics();
		try {
			g.setColor(Color.WHITE);
			g.fillRect(0, 0, s, s);
			g.drawImage(square, uprightTransform(orientation, s), null);
		} finally {
			g.dispose();
		}
		return canvas;
	}

	/** 저장된 그림을 화면에서 바로 보이게 하는 변환(EXIF 방향 값 1~8) */
	private static AffineTransform uprightTransform(int orientation, int s) {
		return switch (orientation) {
			case 2 -> new AffineTransform(-1, 0, 0, 1, s, 0);
			case 3 -> new AffineTransform(-1, 0, 0, -1, s, s);
			case 4 -> new AffineTransform(1, 0, 0, -1, 0, s);
			case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);
			case 6 -> new AffineTransform(0, 1, -1, 0, s, 0);
			case 7 -> new AffineTransform(0, -1, -1, 0, s, s);
			case 8 -> new AffineTransform(0, -1, 1, 0, 0, s);
			default -> new AffineTransform();
		};
	}

	/** 절반씩 줄이다가 마지막에 400×400으로 맞춘다(작은 사진은 늘린다) */
	private static BufferedImage scaleTo(BufferedImage image) {
		BufferedImage current = image;
		while (current.getWidth() >= SIZE * 2) {
			current = resize(current, current.getWidth() / 2, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		}
		return current.getWidth() == SIZE ? current : resize(current, SIZE, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
	}

	private static BufferedImage resize(BufferedImage source, int size, Object interpolation) {
		BufferedImage target = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = target.createGraphics();
		try {
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, interpolation);
			g.drawImage(source, 0, 0, size, size, null);
		} finally {
			g.dispose();
		}
		return target;
	}

	private static byte[] encode(BufferedImage image) throws IOException {
		ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
		try {
			ImageWriteParam param = writer.getDefaultWriteParam();
			param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
			param.setCompressionQuality(JPEG_QUALITY);
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			try (ImageOutputStream stream = ImageIO.createImageOutputStream(out)) {
				writer.setOutput(stream);
				writer.write(null, new IIOImage(image, null, null), param);
			}
			return out.toByteArray();
		} finally {
			writer.dispose();
		}
	}

	private static BusinessException invalid() {
		return new BusinessException(ErrorCode.INVALID_IMAGE);
	}
}
