from __future__ import annotations

import base64
import io
from typing import Optional


def extract_text_from_input(
    content_text: Optional[str],
    file_base64: Optional[str],
    file_format: Optional[str],
) -> str:
    """支持直接纯文本/Markdown 或 Base64 编码的 .md/.txt/.pdf/.docx 文件解析。"""
    if content_text and content_text.strip():
        return content_text.strip()

    if not file_base64:
        raise ValueError("Either content_text or file_base64 must be provided")

    raw_bytes = base64.b64decode(file_base64)
    fmt = (file_format or "txt").lower().lstrip(".")

    if fmt in ("md", "txt", "markdown"):
        for enc in ("utf-8-sig", "utf-8", "gb18030", "gbk"):
            try:
                return raw_bytes.decode(enc).strip()
            except UnicodeDecodeError:
                continue
        return raw_bytes.decode("utf-8", errors="ignore").strip()

    if fmt == "pdf":
        from pypdf import PdfReader

        reader = PdfReader(io.BytesIO(raw_bytes))
        pages = [page.extract_text() or "" for page in reader.pages]
        text = "\n".join(pages).strip()
        if not text:
            raise ValueError("PDF file contains no extractable text")
        return text

    if fmt == "docx":
        from docx import Document

        doc = Document(io.BytesIO(raw_bytes))
        parts = [p.text.strip() for p in doc.paragraphs if p.text and p.text.strip()]
        for table in doc.tables:
            for row in table.rows:
                row_text = " | ".join(cell.text.strip() for cell in row.cells if cell.text.strip())
                if row_text:
                    parts.append(row_text)
        text = "\n".join(parts).strip()
        if not text:
            raise ValueError("DOCX file contains no extractable text")
        return text

    raise ValueError(f"Unsupported file format: {fmt}")
