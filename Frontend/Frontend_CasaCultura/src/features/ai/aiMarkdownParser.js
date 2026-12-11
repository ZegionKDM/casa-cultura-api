/**
 * Parser Markdown seguro (sin v-html) para respuestas estructuradas del Asistente IA.
 * Soporta encabezados, listas, tablas GFM con alineación, separadores, negritas,
 * código en línea y limpieza de escapes innecesarios del LLM (ej. SUPER\_ADMIN -> SUPER_ADMIN).
 */

export function unescapeMarkdown(text) {
  if (!text || typeof text !== 'string') return ''
  return text.replace(/\\([_*#[\]()~`>|+-])/g, '$1')
}

export function parseInlineSegments(rawLine) {
  if (!rawLine || typeof rawLine !== 'string') {
    return [{ text: '', bold: false, code: false }]
  }

  const segments = []
  // Coincide con **negrita** o `código`
  const tokenRegex = /(\*\*(.+?)\*\*|`([^`]+?)`)/g
  let lastIndex = 0
  let match = tokenRegex.exec(rawLine)

  while (match !== null) {
    if (match.index > lastIndex) {
      segments.push({
        text: unescapeMarkdown(rawLine.slice(lastIndex, match.index)),
        bold: false,
        code: false,
      })
    }

    if (match[2] !== undefined) {
      segments.push({
        text: unescapeMarkdown(match[2]),
        bold: true,
        code: false,
      })
    } else if (match[3] !== undefined) {
      segments.push({
        text: unescapeMarkdown(match[3]),
        bold: false,
        code: true,
      })
    }

    lastIndex = tokenRegex.lastIndex
    match = tokenRegex.exec(rawLine)
  }

  if (lastIndex < rawLine.length) {
    segments.push({
      text: unescapeMarkdown(rawLine.slice(lastIndex)),
      bold: false,
      code: false,
    })
  }

  return segments.length > 0
    ? segments
    : [{ text: unescapeMarkdown(rawLine), bold: false, code: false }]
}

function splitTableRow(rawLine) {
  let trimmed = rawLine.trim()
  if (trimmed.startsWith('|')) {
    trimmed = trimmed.slice(1)
  }
  if (trimmed.endsWith('|') && !trimmed.endsWith('\\|')) {
    trimmed = trimmed.slice(0, -1)
  }

  const cells = []
  let current = ''
  for (let i = 0; i < trimmed.length; i += 1) {
    const ch = trimmed[i]
    if (ch === '\\' && trimmed[i + 1] === '|') {
      current += '|'
      i += 1
    } else if (ch === '|') {
      cells.push(current.trim())
      current = ''
    } else {
      current += ch
    }
  }
  cells.push(current.trim())
  return cells
}

function isTableSeparatorLine(rawLine) {
  const trimmed = rawLine.trim()
  if (!trimmed.includes('-')) return false
  const cells = splitTableRow(trimmed)
  if (cells.length === 0) return false
  return cells.every((cell) => /^:?-{2,}:?$/.test(cell.replace(/\s+/g, '')))
}

function parseTableAlignments(separatorLine) {
  return splitTableRow(separatorLine).map((cell) => {
    const compact = cell.replace(/\s+/g, '')
    const startsColon = compact.startsWith(':')
    const endsColon = compact.endsWith(':')
    if (startsColon && endsColon) return 'center'
    if (endsColon) return 'right'
    return 'left'
  })
}

function isPotentialTableRow(rawLine) {
  const trimmed = rawLine.trim()
  if (!trimmed || !trimmed.includes('|')) return false
  if (/^#{1,6}\s+/.test(trimmed)) return false
  return splitTableRow(trimmed).length >= 2
}

/**
 * Convierte respuesta Markdown en bloques estructurados seguros para renderizado Vue.
 */
export function parseStructuredMarkdown(content) {
  if (!content || typeof content !== 'string') return []
  const lines = content.replace(/\r\n/g, '\n').split('\n')
  const blocks = []
  let currentList = null

  const flushList = () => {
    if (currentList && currentList.items.length > 0) {
      blocks.push(currentList)
    }
    currentList = null
  }

  for (let i = 0; i < lines.length; i += 1) {
    const rawLine = lines[i]
    const trimmed = rawLine.trim()

    if (!trimmed) {
      flushList()
      continue
    }

    // Separador horizontal (--- o ***)
    if (/^(?:-{3,}|\*{3,}|_{3,})$/.test(trimmed)) {
      flushList()
      blocks.push({ type: 'divider' })
      continue
    }

    // Tabla Markdown: encabezado + fila separadora (|---|---|) + filas de cuerpo
    if (
      i + 1 < lines.length
      && isPotentialTableRow(rawLine)
      && isTableSeparatorLine(lines[i + 1])
    ) {
      flushList()
      const headerCells = splitTableRow(rawLine)
      const alignments = parseTableAlignments(lines[i + 1])
      const colCount = Math.max(headerCells.length, alignments.length)

      const normalizedHeaders = Array.from({ length: colCount }, (_, colIdx) => ({
        segments: parseInlineSegments(headerCells[colIdx] || ''),
        align: alignments[colIdx] || 'left',
      }))

      const rows = []
      let rowIdx = i + 2
      while (rowIdx < lines.length) {
        const candidate = lines[rowIdx].trim()
        if (!candidate || !candidate.includes('|')) {
          break
        }
        if (isTableSeparatorLine(candidate)) {
          rowIdx += 1
          continue
        }
        const rawCells = splitTableRow(candidate)
        const normalizedRow = Array.from({ length: colCount }, (_, colIdx) => ({
          segments: parseInlineSegments(rawCells[colIdx] || ''),
          align: alignments[colIdx] || 'left',
        }))
        rows.push(normalizedRow)
        rowIdx += 1
      }

      blocks.push({
        type: 'table',
        headers: normalizedHeaders,
        rows,
      })

      i = rowIdx - 1
      continue
    }

    const headingMatch = trimmed.match(/^#{1,4}\s+(.+)$/)
    if (headingMatch) {
      flushList()
      blocks.push({
        type: 'heading',
        segments: parseInlineSegments(headingMatch[1]),
      })
      continue
    }

    const bulletMatch = trimmed.match(/^(?:[-*•]|\d+[.)])\s+(.+)$/)
    if (bulletMatch) {
      if (!currentList) {
        currentList = { type: 'list', items: [] }
      }
      currentList.items.push(parseInlineSegments(bulletMatch[1]))
      continue
    }

    flushList()
    blocks.push({
      type: 'paragraph',
      segments: parseInlineSegments(trimmed),
    })
  }

  flushList()
  return blocks
}
