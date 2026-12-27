package com.jeiel85.nungil.view

import com.jeiel85.nungil.core.Gear
import com.jeiel85.nungil.core.Part
import com.jeiel85.nungil.core.Truck

/** Names and what things do, in Korean. */
object Words {
    fun name(p: Part) = when (p) { Part.BLADE -> "넓은 삽날"; Part.ENGINE -> "힘센 엔진"; Part.WHEELS -> "큰 바퀴"; Part.SALT -> "소금 자루"; Part.BLOWER -> "눈 날리개"; Part.FLASK -> "보온병"; Part.TWIN -> "꼬마 제설차"; Part.BALL -> "눈덩이"; Part.FLAME -> "불대포"; Part.TURBO -> "터보"; Part.CHAINS -> "사슬 바퀴"; Part.HUNTER -> "눈사람 사냥" }
    fun effect(p: Part) = when (p) {
        Part.BLADE -> "한 번에 더 넓게 밀어요"; Part.ENGINE -> "눈이 쌓여도 덜 느려져요"; Part.WHEELS -> "더 빨리 달려요"; Part.SALT -> "차 둘레의 눈이 녹아요"; Part.BLOWER -> "눈을 멀리 날려 보내요"; Part.FLASK -> "골목마다 4초를 더 받아요"
        Part.TWIN -> "작은 제설차가 옆에서 따라와요"; Part.BALL -> "가끔 눈을 먹는 눈덩이가 굴러가요"; Part.FLAME -> "몇 초마다 앞으로 불을 뿜어요"; Part.TURBO -> "터보가 빨리 차고 오래가요"; Part.CHAINS -> "빙판과 세워 둔 차에 끄떡없어요"; Part.HUNTER -> "눈사람이 엽전과 시간을 더 줘요"
    }
    fun name(g: Gear) = when (g) { Gear.STEEL -> "강철판"; Gear.PISTON -> "피스톤"; Gear.OIL -> "윤활유"; Gear.COCOA -> "코코아"; Gear.TILL -> "돈통" }
    fun effect(g: Gear, l: Int) = when (g) { Gear.STEEL -> "삽날이 ${3 * l}% 넓어요"; Gear.PISTON -> "미는 힘이 ${10 * l}% 세요"; Gear.OIL -> "${3 * l}% 더 빨라요"; Gear.COCOA -> "골목마다 ${"%.1f".format(1.5f * l).removeSuffix(".0")}초를 더 받아요"; Gear.TILL -> "엽전을 ${20 * l}% 더 받아요" }
    fun name(t: Truck) = when (t) { Truck.PLOW -> "노랑 제설차"; Truck.TILLER -> "경운기"; Truck.DOZER -> "불도저"; Truck.BAKERY -> "붕어빵 트럭"; Truck.FIRE -> "소방차"; Truck.REINDEER -> "순록 썰매" }
    fun effect(t: Truck) = t.part?.let { "'${name(it)}' 하나를 달고 나가요" } ?: "든든한 첫 차예요"
}
