"""영수증 추출 결과 스키마. Gemini 구조화 출력에 그대로 쓴다."""
from pydantic import BaseModel, Field


class ReceiptData(BaseModel):
    date: str = Field(description="영수증에 인쇄된 결제일. 예: '11/3'")
    item: str = Field(description="손글씨 메모 앞부분의 지출 항목. 예: '중식'")
    description: str = Field(
        description="품목 뒤의 상세 내역 전체. 예: '(홍길동,김프로,시공팀전원) - 화랑골프 연습장 타석 AS'"
    )
    vendor: str = Field(description="영수증에 인쇄된 상호명. 예: '풍년칼국수'")
    amount: int = Field(description="결제 금액 숫자만. 예: 10000")


class ReceiptResponse(BaseModel):
    success: bool
    data: ReceiptData | None = None
    form_text: str | None = Field(default=None, description="양식에 쓸 합친 문장")
    today: str | None = Field(default=None, description="작성일에 넣을 오늘 날짜")
    error: str | None = None


class BatchItem(BaseModel):
    """여러 장 업로드 결과의 파일 한 건."""
    index: int = Field(description="올린 순서. 0부터")
    file_name: str
    success: bool
    data: ReceiptData | None = None
    form_text: str | None = None
    error: str | None = None


class BatchResponse(BaseModel):
    success: bool
    count: int = Field(description="올린 파일 수")
    succeeded: int = Field(description="인식에 성공한 수")
    failed: int = Field(description="실패한 수")
    items: list[BatchItem] = Field(default_factory=list)
    today: str | None = Field(default=None, description="작성일에 넣을 오늘 날짜")
    error: str | None = None


class SaveResponse(BaseModel):
    success: bool
    row: int | None = None
    output: str | None = None
    written_date: str | None = None
    period: str | None = None
    cells: dict | None = None
    error: str | None = None
