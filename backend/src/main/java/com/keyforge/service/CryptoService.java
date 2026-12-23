/**
 * 密码运算服务接口。
 */
package com.keyforge.service;

import com.keyforge.pojo.request.DecryptRequest;
import com.keyforge.pojo.response.DecryptResponse;
import com.keyforge.pojo.request.EncryptRequest;
import com.keyforge.pojo.response.EncryptResponse;
import com.keyforge.pojo.vo.PublicKeyVO;
import com.keyforge.pojo.request.SignRequest;
import com.keyforge.pojo.response.SignResponse;
import com.keyforge.pojo.request.VerifyRequest;
import com.keyforge.pojo.response.VerifyResponse;

public interface CryptoService {

    EncryptResponse encrypt(EncryptRequest request);

    DecryptResponse decrypt(DecryptRequest request);

    SignResponse sign(SignRequest request);

    VerifyResponse verify(VerifyRequest request);

    PublicKeyVO getPublicKey(String keyIdValue);
}
