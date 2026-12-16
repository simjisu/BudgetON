package com.budgeton.common.infra;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.image.Raster;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

/** 사진 처리 시험에 쓰는 이미지를 코드로 만든다(저장소에 이미지 파일을 두지 않는다). */
final class TestImages {

	static final int RED = 0xFF0000;
	static final int GREEN = 0x00FF00;
	static final int BLUE = 0x0000FF;
	static final int YELLOW = 0xFFFF00;

	private TestImages() {
	}

	/** 네 모서리가 왼쪽 위 빨강·오른쪽 위 초록·왼쪽 아래 파랑·오른쪽 아래 노랑인 정사각형 */
	static BufferedImage quadrants(int size) {
		BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				boolean right = x >= size / 2;
				boolean bottom = y >= size / 2;
				image.setRGB(x, y, bottom ? (right ? YELLOW : BLUE) : (right ? GREEN : RED));
			}
		}
		return image;
	}

	static BufferedImage solid(int width, int height, int type, int argb) {
		BufferedImage image = new BufferedImage(width, height, type);
		Graphics2D g = image.createGraphics();
		g.setComposite(java.awt.AlphaComposite.Src);
		g.setColor(new Color(argb, true));
		g.fillRect(0, 0, width, height);
		g.dispose();
		return image;
	}

	static byte[] encode(BufferedImage image, String format) {
		try {
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			if (!ImageIO.write(image, format, out)) {
				throw new IllegalStateException(format + " 쓰기 불가");
			}
			return out.toByteArray();
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

	/** JPEG 앞부분(SOI 바로 뒤)에 EXIF 방향(1~8) 조각을 끼운다 */
	static byte[] withExifOrientation(byte[] jpeg, int orientation) {
		byte[] tiff = {
				'I', 'I', 0x2A, 0x00, 0x08, 0x00, 0x00, 0x00, // 리틀 엔디언 헤더, 첫 IFD 위치 8
				0x01, 0x00, // 항목 1개
				0x12, 0x01, 0x03, 0x00, 0x01, 0x00, 0x00, 0x00, (byte) orientation, 0x00, 0x00, 0x00, // 방향(0x0112, SHORT, 1개)
				0x00, 0x00, 0x00, 0x00 // 다음 IFD 없음
		};
		byte[] exif = "Exif\0\0".getBytes(StandardCharsets.ISO_8859_1);
		int length = 2 + exif.length + tiff.length;
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		out.write(jpeg, 0, 2);
		out.write(0xFF);
		out.write(0xE1);
		out.write(length >> 8);
		out.write(length & 0xFF);
		out.writeBytes(exif);
		out.writeBytes(tiff);
		out.write(jpeg, 2, jpeg.length - 2);
		return out.toByteArray();
	}

	/** 4색(CMYK) JPEG. 색 해석(반전 여부)은 만든 쪽 방식에 따라 달라서, '읽어서 사진으로 바꿀 수 있는지'만 확인한다. */
	static byte[] cmykJpeg(int size) {
		try {
			Raster raster = Raster.createInterleavedRaster(java.awt.image.DataBuffer.TYPE_BYTE, size, size, 4, null);
			java.awt.image.WritableRaster writable = raster.createCompatibleWritableRaster();
			int[] pixel = {0, 255, 255, 0}; // 시안 0·마젠타 255·노랑 255·검정 0 = 빨강
			for (int y = 0; y < size; y++) {
				for (int x = 0; x < size; x++) {
					writable.setPixel(x, y, pixel);
				}
			}
			ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			try (ImageOutputStream stream = ImageIO.createImageOutputStream(out)) {
				writer.setOutput(stream);
				writer.write(null, new IIOImage(writable, null, null), null);
			} finally {
				writer.dispose();
			}
			return out.toByteArray();
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

	/** 크기만 큰 PNG의 머리(IHDR)만 있는 가짜 파일. 크기 검사가 그림을 읽기 전에 일어나는지 본다. */
	static byte[] pngHeaderOnly(int width, int height) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		out.writeBytes(new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A});
		byte[] ihdr = new byte[13];
		putInt(ihdr, 0, width);
		putInt(ihdr, 4, height);
		ihdr[8] = 8; // 비트 깊이
		ihdr[9] = 2; // 색상 종류 RGB
		chunk(out, "IHDR", ihdr);
		return out.toByteArray();
	}

	private static void chunk(ByteArrayOutputStream out, String type, byte[] data) {
		byte[] typeBytes = type.getBytes(StandardCharsets.US_ASCII);
		byte[] length = new byte[4];
		putInt(length, 0, data.length);
		out.writeBytes(length);
		out.writeBytes(typeBytes);
		out.writeBytes(data);
		CRC32 crc = new CRC32();
		crc.update(typeBytes);
		crc.update(data);
		byte[] crcBytes = new byte[4];
		putInt(crcBytes, 0, (int) crc.getValue());
		out.writeBytes(crcBytes);
	}

	private static void putInt(byte[] target, int offset, int value) {
		target[offset] = (byte) (value >> 24);
		target[offset + 1] = (byte) (value >> 16);
		target[offset + 2] = (byte) (value >> 8);
		target[offset + 3] = (byte) value;
	}

	// ---- WebP (손으로 만든 무손실 WebP: 한 가지 색으로 채운 그림) ----

	/** 한 색(RGB)으로 채운 무손실 WebP 한 장 */
	static byte[] webp(int width, int height, int rgb) {
		byte[] vp8l = vp8l(width, height, rgb);
		ByteArrayOutputStream body = new ByteArrayOutputStream();
		body.writeBytes("WEBP".getBytes(StandardCharsets.US_ASCII));
		riffChunk(body, "VP8L", vp8l);
		return riff(body.toByteArray());
	}

	/** 움직이는 WebP. 프레임 색을 차례로 이어 붙인다 */
	static byte[] animatedWebp(int width, int height, int... frameColors) {
		ByteArrayOutputStream body = new ByteArrayOutputStream();
		body.writeBytes("WEBP".getBytes(StandardCharsets.US_ASCII));
		byte[] vp8x = new byte[10];
		vp8x[0] = 0x02; // 움직임 표시
		put24(vp8x, 4, width - 1);
		put24(vp8x, 7, height - 1);
		riffChunk(body, "VP8X", vp8x);
		riffChunk(body, "ANIM", new byte[6]); // 배경색 4바이트 + 반복 횟수 2바이트
		for (int color : frameColors) {
			ByteArrayOutputStream frame = new ByteArrayOutputStream();
			byte[] header = new byte[16];
			put24(header, 6, width - 1);
			put24(header, 9, height - 1);
			put24(header, 12, 100); // 표시 시간(ms)
			frame.writeBytes(header);
			riffChunk(frame, "VP8L", vp8l(width, height, color));
			riffChunk(body, "ANMF", frame.toByteArray());
		}
		return riff(body.toByteArray());
	}

	private static byte[] riff(byte[] body) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		out.writeBytes("RIFF".getBytes(StandardCharsets.US_ASCII));
		byte[] length = new byte[4];
		putIntLe(length, body.length);
		out.writeBytes(length);
		out.writeBytes(body);
		return out.toByteArray();
	}

	private static void riffChunk(ByteArrayOutputStream out, String type, byte[] data) {
		out.writeBytes(type.getBytes(StandardCharsets.US_ASCII));
		byte[] length = new byte[4];
		putIntLe(length, data.length);
		out.writeBytes(length);
		out.writeBytes(data);
		if (data.length % 2 == 1) {
			out.write(0);
		}
	}

	private static void putIntLe(byte[] target, int value) {
		target[0] = (byte) value;
		target[1] = (byte) (value >> 8);
		target[2] = (byte) (value >> 16);
		target[3] = (byte) (value >> 24);
	}

	private static void put24(byte[] target, int offset, int value) {
		target[offset] = (byte) value;
		target[offset + 1] = (byte) (value >> 8);
		target[offset + 2] = (byte) (value >> 16);
	}

	/** 변환·색 캐시 없이 색마다 기호 하나뿐인 부호를 쓰는 가장 단순한 VP8L 비트열(픽셀은 비트를 쓰지 않는다) */
	private static byte[] vp8l(int width, int height, int rgb) {
		BitWriter bits = new BitWriter();
		bits.write(0x2F, 8); // 서명
		bits.write(width - 1, 14);
		bits.write(height - 1, 14);
		bits.write(0, 1); // 알파 없음
		bits.write(0, 3); // 버전
		bits.write(0, 1); // 변환 없음
		bits.write(0, 1); // 색 캐시 없음
		bits.write(0, 1); // 메타 접두 부호 없음
		simpleCode(bits, (rgb >> 8) & 0xFF); // 초록
		simpleCode(bits, (rgb >> 16) & 0xFF); // 빨강
		simpleCode(bits, rgb & 0xFF); // 파랑
		simpleCode(bits, 0xFF); // 알파
		bits.write(1, 1); // 거리 부호: 간단한 부호
		bits.write(0, 1); // 기호 1개
		bits.write(0, 1); // 첫 기호는 1비트
		bits.write(0, 1); // 기호 0
		bits.write(0, 64); // 읽는 쪽이 한 번에 여러 바이트를 읽으므로 뒤에 여유를 둔다
		return bits.toBytes();
	}

	private static void simpleCode(BitWriter bits, int symbol) {
		bits.write(1, 1); // 간단한 부호
		bits.write(0, 1); // 기호 1개
		bits.write(1, 1); // 첫 기호는 8비트
		bits.write(symbol, 8);
	}

	private static final class BitWriter {

		private final ByteArrayOutputStream out = new ByteArrayOutputStream();
		private int current;
		private int used;

		void write(int value, int count) {
			for (int i = 0; i < count; i++) {
				current |= ((value >> i) & 1) << used;
				if (++used == 8) {
					out.write(current);
					current = 0;
					used = 0;
				}
			}
		}

		byte[] toBytes() {
			if (used > 0) {
				out.write(current);
			}
			return out.toByteArray();
		}
	}
}
