# MoMo notification format research

Research date: 2026-10-02.

## Findings

1. Official MoMo article dated 2023-11-09: [merchant payment notification guidance](https://www.momo.vn/tin-tuc/thong-bao/quan-trong-chu-quan-kiem-tra-thong-bao-nhan-tien-5141). The article concerns Đối tác MoMo and advises merchants to enable phone notifications and verify receipt before delivery. An associated official promotional image was found through image search: [image](https://homepage.momocdn.net/blogscontents/momo-upload-api-231109162613-638351439737235130.jpg). Image-search extraction suggests the receipt prefix “Bạn vừa được thanh toán 59.000đ”. This is a research candidate, not a verified Android notification dump. Direct retrieval of the image failed in this environment, so its full wording and field layout have not been independently transcribed/validated.
2. Official article dated 2024-03-20: [transaction notifications shared with staff](https://www.momo.vn/tin-tuc/thong-bao/tien-loi-hon-trong-quan-ly-chu-quan-trai-nghiem-5716). Both owner and authorized staff can receive transaction notifications. A receipt notification therefore does not by itself establish that the money belongs to the phone owner's personal wallet.
3. Official [QR receipt guidance](https://www.momo.vn/qr-da-nang) confirms notifications on successful receipt but does not specify Notification.EXTRA_TITLE/TEXT/BIG_TEXT or publish a complete parser fixture.
4. Official [pending/final transfer guidance](https://www.momo.vn/hoi-dap/vi-sao-tai-khoan-da-bi-tru-tien-nhung-tai-khoan-ngan-hang-nguoi-nhan-chua-nhan-duoc) distinguishes pending, successful and failed transactions. Action phrases alone do not prove completed posting.
5. A public [CashflowTracking repository](https://github.com/dinhnguyen888/CashflowTracking) claims MoMo notification support in its README, but parser files and real fixtures could not be retrieved. This claim is not proof of a supported message layout. Many search results refer to MTN Mobile Money or merchant API callbacks, which do not establish the Vietnamese consumer Android notification format.

## Decision

No new production parser pattern is enabled by this research. The existing MoMo module continues preserving selected-source raw notifications and returning AMBIGUOUS for observed action phrases. The official merchant illustration is useful for future candidate coverage, but is insufficient to establish the three requested personal-wallet layouts or the Android extras/source metadata.

A verified fixture should come from legitimate notification access and retain title/text/bigText/subText/textLines, confirmed package/app version and receipt/post timestamp, with private values replaced. Record completion state and whether the notification concerns the user's own wallet, a merchant account or a staff-shared receipt. Missing source timestamps may later use receivedAt with explicit RECEIVED_FALLBACK provenance after a complete supported body format is established.

No private APIs, account login or banking credentials were used. No fetched repository code was executed. This document records research only; no build/test rerun was required because runtime code was unchanged.
