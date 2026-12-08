package com.ksk.quicksearch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ksk.quicksearch.R
import com.ksk.quicksearch.core.Formatters
import com.ksk.quicksearch.core.Kind
import com.ksk.quicksearch.data.Hit
import com.ksk.quicksearch.ui.theme.AccentColor
import com.ksk.quicksearch.ui.theme.CardColor
import com.ksk.quicksearch.ui.theme.ChipColor
import com.ksk.quicksearch.ui.theme.KakaoColor
import com.ksk.quicksearch.ui.theme.TextMain
import com.ksk.quicksearch.ui.theme.TextSub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * v1.2.8: 검색창 위 세로 아이콘 줄에 쓰는 **원형 버튼**.
 *
 * v1.2.2의 원형 라인 버튼을 세로 높이에 맞춰 **크기를 바꿀 수 있게** 넓혔습니다.
 *
 *  - [appIcon] 이 있으면(폰에 그 앱이 설치돼 있으면) 그 앱의 실제 아이콘을 원형으로 잘라 그대로 그립니다.
 *  - 없으면 1.5dp 원형 외곽선 + 같은 색 아이콘(또는 글자·자음 캐릭터)로 그립니다.
 *
 * @param sizeDp 버튼 지름(dp). [com.ksk.quicksearch.core.RailFit] 이 정한 값을 그대로 받습니다.
 * @param iconRes 안쪽에 그릴 벡터 아이콘(원형 라인 스타일).
 * @param letter 아이콘 대신 그릴 글자(감지된 앱의 첫 글자 등).
 * @param character 여울 `ㅍ` · 솔이 `ㄹ` 처럼 **자음 캐릭터**로 그릴 글자. 조금 크게, 둥근 테두리와 함께 그립니다.
 * @param appIconTint v1.2.9: [appIcon]에 **색만 입히는** 값(피클 원본 아이콘용). null이면 아이콘을 그대로 그립니다.
 * @param iconTint v1.2.10: [iconRes] 벡터 아이콘에 입힐 색. 기본은 버튼 색([color])이고,
 *   `Color.Unspecified` 를 주면 벡터에 들어 있는 색 그대로(태극의 빨강·파랑) 그립니다.
 * @param fullBleed v1.2.10: 참이면 외곽선 없이 [iconRes]를 **버튼 원형 가득** 채워 그립니다(정부 상징처럼
 *   그 자체가 원형인 아이콘용).
 * @param pending v1.2.10: 아이콘을 아직 읽는 중이라는 뜻. 이때는 글자·심볼 폴백을 그리지 않고
 *   **빈 자리만** 두어, 켤 때 잉크(글자·심볼)가 번쩍였다가 아이콘으로 바뀌는 잔상이 생기지 않게 합니다.
 *
 * v1.2.12(성국님 지시): 오른쪽 아이콘은 **군더더기 배경·테두리 없이 버튼 안 최대 크기**로 그립니다.
 *  - [appIcon] 은 [AppIconStore.prepare] 가 여백을 걷어내고 심볼만 채워 둔 그림이라, 원형 심볼(크롬)은
 *    버튼 원을 가득 채우고 원형이 아닌 심볼(유튜브·네이버지도)은 비율 그대로 최대 크기로 그려집니다.
 *    잘라 내면 모양이 망가지므로 **원형으로 자르지 않습니다**(투명한 모서리는 배경이 비칩니다).
 *  - 벡터 심볼 폴백도 18/34 → 21/34 로 키워, 원형 테두리 안에서 조금 더 크게 보이게 했습니다.
 */
@Composable
fun RailButton(
    label: String,
    color: Color,
    sizeDp: Float,
    onClick: () -> Unit,
    iconRes: Int? = null,
    letter: String? = null,
    character: String? = null,
    appIcon: ImageBitmap? = null,
    appIconTint: Color? = null,
    iconTint: Color = color,
    fullBleed: Boolean = false,
    pending: Boolean = false
) {
    // v1.2.10: 아이콘을 읽는 중 — 폴백 글자/심볼을 그리지 않고 자리만 잡아 둡니다(잔상 없음).
    if (pending && appIcon == null) {
        Box(
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
                .border(
                    width = (sizeDp / 34f * 1.5f).coerceAtLeast(1f).dp,
                    color = color.copy(alpha = 0.28f),
                    shape = CircleShape
                )
                .clickable(onClickLabel = label) { onClick() }
        )
        return
    }

    if (appIcon != null) {
        Image(
            bitmap = appIcon,
            contentDescription = label,
            contentScale = ContentScale.Fit,
            // v1.2.9: 피클 원본 아이콘은 모양·눈·명암을 그대로 두고 색만 곱해서 입힙니다(Modulate).
            colorFilter = appIconTint?.let { appIconColorFilter(it) },
            // v1.2.12: 원형으로 자르지 않고, 다듬어 둔 심볼을 버튼 크기에 꽉 맞춰 그립니다.
            //  (원형 심볼은 원 그대로, 사각·둥근사각 심볼은 모양 그대로 최대 크기)
            modifier = Modifier
                .size(sizeDp.dp)
                .clickable(onClickLabel = label) { onClick() }
        )
        return
    }

    val stroke = (sizeDp / 34f * 1.5f).coerceAtLeast(1f)

    // v1.2.10: 정부 상징처럼 그 자체가 원형인 아이콘 — 외곽선 없이 버튼을 가득 채웁니다.
    // v1.2.12: 원형으로 잘라 내지 않습니다. 정부 상징은 가장자리까지 그림이 닿아, 원으로 자르면
    //  테두리 픽셀이 계단처럼 깎여 나갑니다(모양 훼손 금지).
    if (fullBleed && iconRes != null) {
        Image(
            painter = painterResource(id = iconRes),
            contentDescription = label,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(sizeDp.dp)
                .clickable(onClickLabel = label) { onClick() }
        )
        return
    }

    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .border(width = stroke.dp, color = color, shape = CircleShape)
            .clickable(onClickLabel = label) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        when {
            character != null -> CharacterMark(letter = character, color = color, sizeDp = sizeDp)
            iconRes != null -> Icon(
                painter = painterResource(id = iconRes),
                contentDescription = label,
                tint = iconTint,
                // v1.2.12: 18/34 → 21/34 — 테두리 원 안에서 심볼을 조금 더 크게.
                modifier = Modifier.size((sizeDp * 21f / 34f).dp)
            )
            !letter.isNullOrBlank() -> Text(
                text = letter,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = (sizeDp * 13f / 34f).sp,
                    fontWeight = FontWeight.Medium
                ),
                color = color
            )
        }
    }
}

/**
 * v1.2.8: 여울(`ㅍ`) · 솔이(`ㄹ`) 캐릭터.
 *
 * 둥근 버튼 안에 지정된 자음을 그 색으로 그립니다. 버튼이 충분히 크면(30dp 이상)
 * 자음 위에 **두 눈**을 작게 찍어 캐릭터처럼 보이게 하고, 작을 때는 자음 실루엣만 깔끔하게 남깁니다.
 */
@Composable
private fun CharacterMark(letter: String, color: Color, sizeDp: Float) {
    if (sizeDp < 30f) {
        Text(
            text = letter,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = (sizeDp * 0.60f).sp,
                fontWeight = FontWeight.Bold
            ),
            color = color
        )
        return
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy((sizeDp * 0.12f).dp)) {
            repeat(2) {
                Box(
                    modifier = Modifier
                        .size((sizeDp * 0.11f).dp)
                        .clip(CircleShape)
                        .background(color)
                )
            }
        }
        Text(
            text = letter,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = (sizeDp * 0.46f).sp,
                lineHeight = (sizeDp * 0.50f).sp,
                fontWeight = FontWeight.Bold
            ),
            color = color,
            modifier = Modifier.offset(y = (-sizeDp * 0.02f).dp)
        )
    }
}

/**
 * v1.2.10: 버튼 안쪽에 쓸 **설치된 앱의 실제 아이콘** 상태.
 *
 * v1.2.9까지는 화면을 그리는 중(메인 스레드)에 `PackageManager.getApplicationIcon` 을 그때그때 불렀고,
 * 화면이 다시 만들어질 때마다 같은 아이콘을 또 읽어 켤 때마다 잔상이 깜빡였습니다. 이제는
 *
 *  - [AppIconStore] 에 이미 있는 아이콘은 **첫 프레임부터** 그대로 돌려주고(재로딩 없음),
 *  - 아직 없는 패키지만 백그라운드에서 한 번 읽어 캐시에 넣고,
 *  - 읽는 동안에는 [RailIconState.pending] 으로 알려 폴백 글자·심볼 대신 빈 자리만 그리게 합니다.
 */
@Composable
fun rememberRailIcon(packages: List<String>): RailIconState {
    if (packages.isEmpty()) return RailIconState.NONE
    val context = LocalContext.current
    val key = packages.joinToString("|") { it.trim() }
    var state by remember(key) { mutableStateOf(AppIconStore.resolve(packages)) }
    LaunchedEffect(key) {
        if (!state.pending) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) { AppIconStore.load(context, packages) }
        state = if (loaded != null) {
            RailIconState(loaded, pending = false)
        } else {
            // 읽어 보니 아이콘이 없음(미설치 등) — 이제 글자·심볼 폴백을 그립니다.
            AppIconStore.resolve(packages)
        }
    }
    return state
}

/**
 * v1.2.9: 앱 아이콘에 **색만** 입히는 필터.
 *
 * 원본 아이콘의 **밝기(명암)만** 남기고 그 밝기에 지정한 색을 곱합니다(휘도 → 색).
 * 그래서 눈·윤곽·그림자 같은 디테일은 그대로 살고, 원래 아이콘이 무슨 색이든 결과는
 * 지정한 색 계열(여울 연분홍 `#FFB6C1`, 솔이 하늘색 `#4FC3F7`)로 보입니다.
 * 단순 `BlendMode.Modulate`는 원본 색을 그대로 곱해서, 초록 아이콘이면 올리브색처럼
 * 엉뚱한 색이 나오기 때문에 밝기 기준으로 바꿉니다.
 */
fun appIconColorFilter(tint: Color): ColorFilter {
    // 사람 눈이 느끼는 밝기(Rec.709 휘도)로 바꾼 뒤, 그 밝기에 색을 곱합니다.
    val lr = 0.2126f
    val lg = 0.7152f
    val lb = 0.0722f
    val tr = tint.red
    val tg = tint.green
    val tb = tint.blue
    val matrix = floatArrayOf(
        lr * tr, lg * tr, lb * tr, 0f, 0f,
        lr * tg, lg * tg, lb * tg, 0f, 0f,
        lr * tb, lg * tb, lb * tb, 0f, 0f,
        0f, 0f, 0f, 1f, 0f
    )
    return ColorFilter.colorMatrix(ColorMatrix(matrix))
}

@Composable
fun IconAction(
    iconRes: Int,
    label: String,
    onClick: () -> Unit,
    tint: Color = TextSub,
    boxSize: Int = 36,
    iconSize: Int = 20
) {
    Box(
        modifier = Modifier
            .size(boxSize.dp)
            .clip(CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(iconSize.dp)
        )
    }
}

@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    focusRequester: FocusRequester,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(46.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(CardColor)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // v1.2.0: 돋보기 아이콘을 기존 17dp 에서 5dp 키운 22dp 로.
        Icon(
            painter = painterResource(id = R.drawable.ic_search),
            contentDescription = null,
            tint = AccentColor,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            // v1.2.0: 빈 검색창 안내 문구('무엇이든 검색')를 없앴습니다.
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextMain),
                singleLine = true,
                cursorBrush = SolidColor(AccentColor),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Search
                ),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() })
            )
        }
        if (value.isNotEmpty()) {
            IconAction(
                iconRes = R.drawable.ic_close,
                label = "지우기",
                onClick = { onValueChange("") },
                tint = TextSub,
                boxSize = 28,
                iconSize = 16
            )
        }
    }
}

/**
 * 소제목 머리글.
 *
 * v1.2.7: **모든 소제목**(첫 번째 포함) 위에 **좌측 맨 앞부터 우측 끝까지** 가로 1dp 구분선을 긋고,
 * 그 선에서 2dp(약 5~6px) 아래에 아이콘·소제목·건수를 놓습니다.
 * v1.2.6 의 drawBehind 오프셋 방식은 없애고, 위에서부터 `선(전체 너비) → Spacer(2.dp) → 아이콘 + 소제목 줄`
 * 순서로 세로로 쌓았습니다.
 *
 * v1.2.8: **들여쓰기를 없앴습니다.** 구분선 시작점 · 소제목 아이콘의 눈에 보이는 왼쪽 끝 ·
 * 결과값 카드의 [KindMark] 왼쪽 끝이 모두 같은 x 좌표에 서게 맞춥니다.
 * (v1.2.7까지는 줄에 start 4dp, 결과 카드에 start 11dp 가 붙어 세 줄의 시작선이 서로 어긋났습니다.)
 */
@Composable
fun SectionHeader(
    title: String,
    total: Int,
    kind: String? = null,
    showTopLine: Boolean = true
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 5.dp)
    ) {
        if (showTopLine) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(AccentColor)
            )
            Spacer(Modifier.height(2.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (kind != null) {
                Icon(
                    painter = painterResource(id = kindIcon(kind)),
                    contentDescription = Kind.label(kind),
                    tint = AccentColor,
                    // v1.2.6: 소제목 아이콘을 13dp → 20dp 로 키웠습니다.
                    // v1.2.8: 벡터마다 다른 안쪽 여백만큼 왼쪽으로 당겨 **그림의 왼쪽 끝**을 구분선·결과값과 맞춥니다.
                    modifier = Modifier
                        .size(20.dp)
                        .offset(x = (-kindIconStartInsetDp(kind)).dp)
                )
            } else {
                Text("•", style = MaterialTheme.typography.titleMedium, color = AccentColor)
            }
            Spacer(Modifier.width(6.dp))
            Text(title, style = MaterialTheme.typography.labelLarge, color = AccentColor)
            Spacer(Modifier.width(6.dp))
            Text(
                "${Formatters.count(total)}건",
                style = MaterialTheme.typography.labelSmall,
                color = TextSub
            )
        }
    }
}

/**
 * v1.2.8: 소제목 아이콘(20dp)의 벡터 안쪽 왼쪽 여백(dp).
 *
 * 벡터는 24 칸 중 가운데에 그림이 있어(예: ic_app 은 x=5 부터) 그냥 두면 아이콘 그림이
 * 구분선·결과값보다 1.7~4.2dp 오른쪽에서 시작합니다. 그 차이만큼 왼쪽으로 당겨
 * 세 줄의 시작선을 눈으로 보아도 같게 만듭니다.
 */
private fun kindIconStartInsetDp(kind: String): Float = when (kind) {
    Kind.APP -> 4.17f
    Kind.NOTION -> 2.25f
    Kind.DRIVE -> 1.67f
    Kind.BOOKMARK -> 3.33f
    Kind.CONTACT -> 3.33f
    Kind.FILE -> 3.33f
    Kind.SMS -> 1.67f
    Kind.CALL -> 2.50f
    Kind.PHONE_SECTION -> 2.50f
    else -> 2.50f
}

/** 결과 종류를 한눈에 구분하는 아이콘. */
fun kindIcon(kind: String): Int = when (kind) {
    Kind.APP -> R.drawable.ic_app
    Kind.NOTION -> R.drawable.ic_notion
    Kind.DRIVE -> R.drawable.ic_drive
    Kind.BOOKMARK -> R.drawable.ic_bookmark
    Kind.CONTACT -> R.drawable.ic_contact
    Kind.FILE -> R.drawable.ic_file
    Kind.SMS -> R.drawable.ic_sms
    Kind.CALL -> R.drawable.ic_call
    Kind.PHONE_SECTION -> R.drawable.ic_phone
    else -> R.drawable.ic_search
}

@Composable
fun KindMark(kind: String) {
    Box(
        modifier = Modifier
            .size(KIND_MARK_DP.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(ChipColor)
            .testTag(TAG_KIND_MARK),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(id = kindIcon(kind)),
            contentDescription = Kind.label(kind),
            tint = if (kind == Kind.NOTION || kind == Kind.BOOKMARK) AccentColor else TextSub,
            modifier = Modifier.size(15.dp)
        )
    }
}

/** 결과 줄 왼쪽 아이콘 자리의 한 변(dp). 앱 아이콘·연락처 사진도 같은 크기를 씁니다. */
val KIND_MARK_DP = 27

internal const val TAG_KIND_MARK = "kindMark"
internal const val TAG_HIT_APP_ICON = "hitAppIcon"
internal const val TAG_HIT_CONTACT_PHOTO = "hitContactPhoto"

/**
 * v1.2.19: 결과 줄 왼쪽의 [KindMark] 자리를 **실제 그림**으로 채웁니다(성국님 지시).
 *
 *  - 앱([Kind.APP]): [AppIconStore] 에서 그 패키지의 실제 아이콘을 백그라운드에서 한 번 읽어
 *    메모리에 기억하고, 다듬은 그림([AppIconStore.prepare] — 무채색 배경 제거·최대 비율 확대)을
 *    [KindMark] 와 같은 27dp 자리에 그립니다.
 *  - 연락처([Kind.CONTACT]): [ContactPhotoStore] 에서 등록된 프로필 사진을 백그라운드에서 읽어
 *    **원형**(`CircleShape` · `ContentScale.Crop`)으로 같은 27dp 자리에 그립니다.
 *  - 그 밖의 종류, 로드 전, 미설치·사진 없음·읽기 실패: 기존 [KindMark] 폴백.
 *
 * 색인 단계에서는 아무것도 읽지 않으므로 검색·색인 속도에는 영향이 없습니다.
 */
@Composable
fun HitMark(hit: Hit) {
    when (hit.kind) {
        Kind.APP -> {
            val icon = rememberHitAppIcon(hit.ref)
            if (icon != null) {
                Image(
                    bitmap = icon,
                    contentDescription = Kind.label(hit.kind),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(KIND_MARK_DP.dp)
                        .testTag(TAG_HIT_APP_ICON)
                )
            } else {
                KindMark(hit.kind)
            }
        }
        Kind.CONTACT -> {
            val photo = rememberContactPhoto(hit.sourceKey)
            if (photo != null) {
                Box(
                    modifier = Modifier
                        .size(KIND_MARK_DP.dp)
                        .clip(CircleShape)
                        .testTag(TAG_HIT_CONTACT_PHOTO)
                ) {
                    Image(
                        bitmap = photo,
                        contentDescription = hit.title.ifBlank { Kind.label(hit.kind) },
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                KindMark(hit.kind)
            }
        }
        else -> KindMark(hit.kind)
    }
}

/**
 * v1.2.19: 앱 결과 한 줄에 쓸 실제 아이콘. 캐시에 있으면 **첫 프레임부터** 그대로 쓰고,
 * 처음 보는 패키지만 백그라운드([Dispatchers.IO])에서 한 번 읽습니다.
 *
 * 미설치·읽기 실패는 [AppIconStore] 가 "없음"으로 확정하므로 다시 읽지 않고 [KindMark] 폴백이 유지됩니다.
 */
@Composable
internal fun rememberHitAppIcon(packageName: String): ImageBitmap? {
    val key = packageName.trim()
    if (key.isEmpty()) return null
    val context = LocalContext.current
    var icon by remember(key) { mutableStateOf(AppIconStore.icon(key)) }
    LaunchedEffect(key) {
        if (icon != null || AppIconStore.isMissing(key)) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) { AppIconStore.load(context, listOf(key)) }
        if (loaded != null) icon = loaded
    }
    return icon
}

/**
 * v1.2.19: 연락처 결과 한 줄에 쓸 프로필 사진. [rememberHitAppIcon] 과 같은 규칙입니다.
 * 색인 `sourceKey`(`contact:<id>`)에서 연락처 id 를 꺼내 읽고, 사진이 없으면 null(→ [KindMark] 폴백).
 */
@Composable
internal fun rememberContactPhoto(sourceKey: String): ImageBitmap? {
    val contactId = ContactPhotoStore.contactIdOf(sourceKey) ?: return null
    val context = LocalContext.current
    var photo by remember(contactId) { mutableStateOf(ContactPhotoStore.photo(contactId)) }
    LaunchedEffect(contactId) {
        if (photo != null || ContactPhotoStore.isKnown(contactId)) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) { ContactPhotoStore.load(context, contactId) }
        if (loaded != null) photo = loaded
    }
    return photo
}

private fun metaLine(hit: Hit): String {
    val parts = ArrayList<String>(3)
    if (hit.subtitle.isNotBlank()) parts.add(hit.subtitle)
    if (hit.modified > 0L) parts.add(Formatters.relativeTime(hit.modified))
    if (hit.searchCount > 0) parts.add("조회 ${hit.searchCount}")
    return parts.joinToString(" · ")
}

/**
 * 결과 카드 한 장. v1.2.5: 연락처의 **전화·문자·카톡 버튼만** 오른쪽에 두고,
 * 그 밖의 결과(노션·드라이브·북마크·파일·앱·문자·통화기록 등)는 오른쪽 바로가기 아이콘 없이
 * **카드 전체를 탭해** 열립니다(행을 가리지 않아 누르기 편합니다).
 */
@Composable
fun HitCard(
    hit: Hit,
    onClick: () -> Unit,
    onCall: (() -> Unit)? = null,
    onSms: (() -> Unit)? = null,
    onKakao: (() -> Unit)? = null
) {
    Row(
        // v1.2.6: 카드 배경·둥근 모서리를 없애 배경 없는 한 줄로 그립니다.
        // v1.2.8: 왼쪽 들여쓰기를 없애(0dp) [KindMark] 왼쪽 끝이 소제목 구분선·아이콘과 같은 선에 서게 합니다.
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(start = 0.dp, end = 11.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HitMark(hit)
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = hit.title.ifBlank { "(제목 없음)" },
                style = MaterialTheme.typography.titleMedium,
                color = TextMain,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val meta = metaLine(hit)
            if (meta.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSub,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (onCall != null) {
            IconAction(R.drawable.ic_phone, "전화 걸기", onCall, tint = AccentColor, boxSize = 30, iconSize = 16)
        }
        if (onSms != null) {
            IconAction(R.drawable.ic_sms, "문자 보내기", onSms, tint = AccentColor, boxSize = 30, iconSize = 16)
        }
        if (onKakao != null) {
            IconAction(R.drawable.ic_kakao, "카카오톡 열기", onKakao, tint = KakaoColor, boxSize = 30, iconSize = 17)
        }
    }
}

/**
 * v1.2.6: 배경 박스를 없애고 [label]을 **흰색([TextMain])·오른쪽 정렬**로만 보여 줍니다.
 * 줄 전체를 눌러도 되도록 폭은 그대로 두고, 누르는 영역만 남깁니다.
 */
@Composable
fun SeeAllPill(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = label) { onClick() }
            .padding(vertical = 9.dp, horizontal = 4.dp),
        contentAlignment = Alignment.CenterEnd
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = TextMain
        )
    }
}

@Composable
fun StatusChip(text: String, onClick: (() -> Unit)? = null) {
    val action = onClick
    val base = Modifier
        .clip(RoundedCornerShape(50))
        .background(ChipColor)
    val modifier = if (action != null) {
        base.clickable { action() }.padding(horizontal = 14.dp, vertical = 8.dp)
    } else {
        base.padding(horizontal = 14.dp, vertical = 8.dp)
    }
    Text(text = text, style = MaterialTheme.typography.labelMedium, color = TextMain, modifier = modifier)
}

@Composable
fun SettingCard(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(CardColor)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = AccentColor)
        content()
    }
}

@Composable
fun FieldLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = TextSub)
}

@Composable
fun LabeledField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    password: Boolean = true,
    singleLine: Boolean = true
) {
    FieldLabel(label)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(ChipColor)
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        if (value.isEmpty()) {
            Text(hint, style = MaterialTheme.typography.bodySmall, color = TextSub)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            textStyle = MaterialTheme.typography.bodySmall.copy(color = TextMain),
            singleLine = singleLine,
            cursorBrush = SolidColor(AccentColor),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None
        )
    }
}

@Composable
fun PrimaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (enabled) AccentColor else ChipColor)
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 13.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (enabled) Color.White else TextSub)
    }
}

@Composable
fun SecondaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ChipColor)
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 13.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (enabled) TextMain else TextSub)
    }
}
