package com.szu.fandazi.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * 手机号摘要：库里只存 SHA-256(密钥 + 手机号)，不存明文手机号。
 * 同一密钥下同一手机号摘要稳定，因此可作为 user.phone_lookup_hash 唯一键。
 */
public final class PhoneHash {

	private PhoneHash() {
	}

	public static byte[] hash(String phone, String pepper) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			return digest.digest((pepper + "|" + phone).getBytes(StandardCharsets.UTF_8));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}
}
