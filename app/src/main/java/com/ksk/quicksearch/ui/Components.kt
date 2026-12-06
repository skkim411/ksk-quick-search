package com.ksk.quicksearch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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

/**
 * v1.2.2: 검색창 위 세로 버튼 줄에 쓰는 **원형 라인 버튼**.
 *
 * 배경을 채우지 않고 1.5dp 원형 외곽선만 두르며, 안쪽 아이콘도 같은 포인트 색([color])으로 그립니다.
 * 검색어 유무와 상관없이 이 모양과 색이 그대로 유지됩니다.
 *
 * @param iconRes 안쪽에 그릴 아이콘. [dots]가 true면 쓰지 않습니다.
 * @param dots 가운데에 점 3개(`···`)를 그립니다(더보기·접기 버튼).
 * @param letter 아이콘 대신 그릴 글자(여울 `여`, 솔이 `솔`, 감지된 앱 첫 글자).
 * @param sizeDp 버튼 지름(v1.2.3: 10개까지 쌓을 수 있게 기본 34dp).
 */
@Composable
fun CircleLineButton(
    label: String,
    color: Color,
    onClick: () -> Unit,
    iconRes: Int? = null,
    dots: Boolean = false,
    letter: String? = null,
    sizeDp: Int = 34
) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .border(width = 1.5.dp, color = color, shape = CircleShape)
            .clickable(onClickLabel = label) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (dots) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                repeat(3) {
                    Box(
                        modifier = Modifier
                            .size(3.dp)
                            .clip(CircleShape)
                            .background(color)
                    )
                }
            }
        } else if (iconRes != null) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = label,
                tint = color,
                modifier = Modifier.size(18.dp)
            )
        } else if (!letter.isNullOrBlank()) {
            Text(
                text = letter,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                color = color
            )
        }
    }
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
 * v1.2.6: 소제목 아이콘 벡터는 24dp 도화지 안에 2~5dp 여백을 두고 그려져 있어, 선을 아이콘 칸 끝에
 * 맞추면 실제 그림과 3~5dp 떨어져 보입니다. 그 여백만큼 선을 아이콘 쪽으로 더 그어 **그림 끝선에 0px** 로
 * 닿게 합니다(그리는 위치만 넓힐 뿐 레이아웃은 그대로).
 */
private val HeaderLineIconOverlap = 5.dp

@Composable
fun SectionHeader(
    title: String,
    total: Int,
    kind: String? = null,
    showTopLine: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 5.dp, start = 4.dp),
        // v1.2.6: 구분선(1dp)이 아이콘 위쪽 끝선과 같은 높이에서 시작하도록 위쪽 정렬합니다.
        verticalAlignment = Alignment.Top
    ) {
        if (kind != null) {
            Icon(
                painter = painterResource(id = kindIcon(kind)),
                contentDescription = Kind.label(kind),
                tint = AccentColor,
                // v1.2.6: 소제목 아이콘을 13dp → 20dp 로 키웠습니다.
                modifier = Modifier.size(20.dp)
            )
        } else {
            Text("•", style = MaterialTheme.typography.titleMedium, color = AccentColor)
        }
        // v1.2.6: 아이콘 바로 오른쪽(0dp 간격)에서 시작하는 칸. 맨 위에 구분선을 두고 그 아래에
        // 소제목·건수를 놓아, 선의 시작점이 아이콘 오른쪽 위 끝선에 0px 로 닿습니다.
        Column(Modifier.weight(1f)) {
            if (showTopLine) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .drawBehind {
                            val overlap = HeaderLineIconOverlap.toPx()
                            drawRect(
                                color = AccentColor,
                                topLeft = Offset(-overlap, 0f),
                                size = Size(size.width + overlap, size.height)
                            )
                        }
                )
            }
            Row(
                modifier = Modifier.padding(start = 6.dp, top = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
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
            .size(27.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(ChipColor),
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
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        KindMark(hit.kind)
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
