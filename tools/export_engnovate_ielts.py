#!/usr/bin/env python3
"""Rebuild the complete offline IELTS Reading + Listening banks from the cached Engnovate site.

The cache is populated by tools/scrape_engnovate_site.py from the public offline library
(engnovate-obliteration.vercel.app) into external/engnovate/site (gitignored).
Only reading_fallback.json and listening_fallback.json are rewritten; writing/speaking banks are
managed by their own importers.
"""
from __future__ import annotations
import argparse
import json, re, sys
from pathlib import Path
from collections import Counter, defaultdict

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / 'tools'))
from engnovate_dom import parse_html, Node

CACHE = ROOT / 'external/engnovate'
SITE = CACHE / 'site'


def norm_ws(s: str) -> str:
    return re.sub(r'\s+', ' ', (s or '').replace('\xa0', ' ')).strip()


def extract_meta_and_html(page_html: str):
    # Next.js RSC payload is pushed as JS string literal in self.__next_f.push([1,"..."])
    for m in re.finditer(r'self\.__next_f\.push\(\[1,(".*?")\]\)</script>', page_html, re.S):
        try:
            dec = json.loads(m.group(1))
        except Exception:
            continue
        i = dec.find('"questions":[')
        if i < 0:
            continue
        j = dec.rfind('{"skill":', 0, i)
        if j < 0:
            j = dec.rfind('{"skill":"', 0, i)
        if j < 0:
            continue
        depth = 0; instr = False; esc = False; end = None
        for k in range(j, len(dec)):
            c = dec[k]
            if instr:
                if esc: esc = False
                elif c == '\\': esc = True
                elif c == '"': instr = False
            else:
                if c == '"': instr = True
                elif c == '{': depth += 1
                elif c == '}':
                    depth -= 1
                    if depth == 0:
                        end = k + 1; break
        if end:
            return json.loads(dec[j:end])
    raise ValueError('test metadata not found')


def strip_scripts(page_html: str) -> str:
    s = re.sub(r'<script\b[^>]*>.*?</script>', '', page_html, flags=re.S | re.I)
    s = re.sub(r'<style\b[^>]*>.*?</style>', '', s, flags=re.S | re.I)
    return s


def is_block_class(n: Node, skill: str, kind: str) -> bool:
    return any(f'ielts-{skill}-{kind}' in c for c in n.classes())


def has_ctrl(n: Node, ctrl_names: set[str]) -> bool:
    for x in n.iter():
        if x.tag in ('input', 'select', 'textarea'):
            name = x.attrs.get('name', '')
            if name in ctrl_names:
                return True
    return False


def has_qnum(n: Node) -> bool:
    for x in n.iter():
        if any('question-number' in c for c in x.classes()):
            return True
    return False


def leading_label(block: Node | None) -> str | None:
    if block is None:
        return None
    # Prefer first <strong>/<b> direct/descendant; else first token of text.
    for x in block.iter():
        if x.tag in ('strong', 'b'):
            t = norm_ws(x.text()).rstrip('.').strip()
            if re.fullmatch(r'[A-Z]', t):
                return t
            break
    t = norm_ws(block.text())
    m = re.match(r'^([A-Z])\b', t)
    return m.group(1) if m else None


class TestParser:
    def __init__(self, skill: str, slug: str, folder: Path):
        self.skill = skill
        self.slug = slug
        self.folder = folder
        page = (folder / 'page.html').read_text(encoding='utf-8', errors='replace')
        self.meta = extract_meta_and_html(page)
        self.answers = json.loads((folder / 'answers.json').read_text(encoding='utf-8'))
        self.doc = parse_html(strip_scripts(page))
        self.title = self.meta.get('title') or slug
        self.total = int(self.meta.get('total') or 40)
        self.questions_meta = self.meta.get('questions') or []
        self.name_to_meta = {}
        self.num_to_meta = {}
        for q in self.questions_meta:
            self.name_to_meta[q['name']] = q
            for num in q['numbers']:
                self.num_to_meta[int(num)] = q
        self.ctrl_names = set(self.name_to_meta)
        self._build_controls()
        self.part_groups = {}
        self._parse_groups()

    def part_of_num(self, n: int) -> int:
        a = self.answer_for(n)
        if str(a.get('part', '')).strip().isdigit():
            return int(a.get('part'))
        qp = self.meta.get('qpart') or {}
        try:
            return int(qp.get(str(n)) or qp.get(n) or 1)
        except Exception:
            return 1

    def answer_for(self, n: int) -> dict:
        return self.answers.get('answers', {}).get(str(n), {}) or {}

    def combined_answer(self, nums: list[int]) -> str:
        if len(nums) == 1:
            return str(self.answer_for(nums[0]).get('answer', '') or '').strip()
        out = []
        for n in nums:
            a = str(self.answer_for(n).get('answer', '') or '').strip()
            if not a:
                continue
            for alt in re.split(r'\s*/\s*', a):
                alt = alt.strip()
                if alt and not any(x.lower() == alt.lower() for x in out):
                    out.append(alt)
        return ' / '.join(out)

    def group_answer_fields(self, nums: list[int]) -> tuple[str, str]:
        def collect(field: str) -> str:
            parts: list[str] = []
            seen: set[str] = set()
            for n in nums:
                a = self.answer_for(n)
                val = str(a.get(field, '') or '').strip()
                if not val or val in ('—', '-') or val in seen:
                    continue
                seen.add(val)
                parts.append(val if len(nums) == 1 else f'Q{n}: {val}')
            return '\n'.join(parts)

        return collect('evidence'), collect('explanation')

    def _build_controls(self):
        self.controls_by_name = defaultdict(list)
        self.control_by_id = {}
        for n in self.doc.iter():
            if n.tag in ('input', 'select', 'textarea'):
                name = n.attrs.get('name', '')
                if name in self.ctrl_names:
                    self.controls_by_name[name].append(n)
                if n.attrs.get('id'):
                    self.control_by_id[n.attrs['id']] = n
        # transcript matching-heading labels: direct child question-item -> next block letter
        self.transcript_labels = {}
        for tr in self.doc.iter():
            if not tr.attrs.get('id', '').startswith(f'ielts-{self.skill}-transcript-'):
                continue
            children = [c for c in tr.children if isinstance(c, Node)]
            for idx, c in enumerate(children):
                if not has_ctrl(c, self.ctrl_names):
                    continue
                label = None
                for nxt in children[idx + 1:]:
                    if norm_ws(nxt.text()):
                        label = leading_label(nxt)
                        break
                for ctrl in c.iter():
                    if ctrl.tag == 'select' and ctrl.attrs.get('name') in self.ctrl_names:
                        if label:
                            self.transcript_labels[ctrl.attrs['name']] = label

    def _collect_instruction_lines(self, node: Node) -> list[str]:
        lines: list[str] = []

        def flatten_plain(n: Node) -> list[str]:
            # plain table/list without question controls -> readable lines
            if n.tag == 'table':
                out = []
                for tr in n.iter():
                    if tr.tag != 'tr':
                        continue
                    p = tr.parent
                    ok = True
                    while p is not None and p is not n:
                        if p.tag == 'table': ok = False; break
                        p = p.parent
                    if not ok: continue
                    cells = [norm_ws(c.text()) for c in tr.children if isinstance(c, Node) and c.tag in ('td', 'th')]
                    cells = [c for c in cells if c]
                    if cells: out.append(' | '.join(cells))
                return out
            if n.tag in ('ul', 'ol'):
                out = []
                for li in n.iter():
                    if li.tag == 'li':
                        # closest list parent should be n for top-level li
                        t = norm_ws(li.text())
                        if t: out.append(('• ' if n.tag == 'ul' else '') + t)
                return out
            t = norm_ws(n.text())
            return [t] if t else []

        def walk(n: Node):
            if n.tag in ('input', 'select', 'textarea', 'script', 'style', 'option'):
                return
            if any('question-number' in c for c in n.classes()):
                return
            if n.tag in ('p', 'li', 'tr'):
                if has_ctrl(n, self.ctrl_names):
                    return
                t = norm_ws(n.text())
                if t: lines.append(t)
                return
            if n.tag in ('table', 'ul', 'ol'):
                if has_ctrl(n, self.ctrl_names):
                    return
                lines.extend(flatten_plain(n))
                return
            # wrapper div etc: recurse children; include direct text? only if no children block? 
            for c in n.children:
                if isinstance(c, Node):
                    walk(c)
                else:
                    t = norm_ws(c)
                    if t:
                        lines.append(t)

        walk(node)
        # dedupe consecutive duplicates
        out = []
        for l in lines:
            if l and (not out or out[-1] != l):
                out.append(l)
        return out

    def _parse_groups(self):
        for sec in self.doc.iter():
            sid = sec.attrs.get('id', '')
            m = re.fullmatch(rf'ielts-{self.skill}-question-section-(\d+)', sid)
            if not m:
                continue
            part = int(m.group(1))
            groups = []
            cur = None
            for child in sec.children:
                if not isinstance(child, Node):
                    continue
                cls = child.classes()
                if child.tag == 'h2' and any('question-section-heading' in c for c in cls):
                    heading = norm_ws(child.text())
                    rm = re.search(r'Questions?\s+(\d+)\s*(?:[-–—]\s*(\d+))?', heading, re.I)
                    if rm:
                        lo = int(rm.group(1)); hi = int(rm.group(2) or rm.group(1))
                    else:
                        lo, hi = 1, self.total
                    cur = {'heading': heading, 'lo': lo, 'hi': hi, 'content': None, 'questions': None, 'lines': []}
                    groups.append(cur)
                elif cur is not None and child.tag == 'div' and any(f'ielts-{self.skill}-question-section-content' in c for c in cls):
                    cur['content'] = child
                    cur['lines'] = self._collect_instruction_lines(child)
                elif cur is not None and child.tag == 'div' and any(f'ielts-{self.skill}-questions' in c for c in cls):
                    cur['questions'] = child
            for g in groups:
                glines = [g['heading']] if g['heading'] else []
                glines.extend(g['lines'])
                g['instructions'] = '\n'.join(glines).strip()
                g['legend'] = self._parse_legend(g['lines'])
            self.part_groups[part] = groups

    def _parse_legend(self, lines: list[str]) -> dict[str, str]:
        out: dict[str, str] = {}
        # List-of-headings lines are sometimes rendered as "i Heading text" without a dot.
        # Accept both "A. text" / "i) text" and bare-key lines; callers only apply the legend
        # when every option key is present.
        pat = re.compile(r'^\s*([A-Za-z0-9]{1,4})(?:\s*[.):]\s*|\s+)(.+?)\s*$')
        for raw in lines:
            for chunk in re.split(r'\s+\|\s+', raw):
                chunk = norm_ws(chunk)
                if not chunk:
                    continue
                m = pat.match(chunk)
                if not m:
                    continue
                k = m.group(1).strip()
                v = m.group(2).strip().rstrip('|').strip()
                if k and v and 1 <= len(k) <= 4:
                    out.setdefault(k, v)
        return out

    def legend_for_num(self, n: int, part: int) -> dict[str, str]:
        for g in self.part_groups.get(part, []):
            if g['lo'] <= n <= g['hi']:
                return g.get('legend') or {}
        return {}

    def instructions_for_num(self, n: int, part: int) -> str:
        for g in self.part_groups.get(part, []):
            if g['lo'] <= n <= g['hi']:
                return g['instructions']
        return ''

    def controls(self, q: dict) -> list[Node]:
        return self.controls_by_name.get(q['name'], [])

    def _is_option_div(self, n: Node) -> bool:
        return any(c == f'ielts-{self.skill}-option' for c in n.classes())

    def serialize(self, node: Node, q: dict, skip_controls: bool, skip_options: bool = True, list_sep: bool = False) -> str:
        parts = []
        qnums = set(int(x) for x in q['numbers'])

        def rec(n):
            if isinstance(n, str):
                parts.append(n); return
            if n.tag in ('script', 'style', 'option'):
                return
            if n.tag == 'br':
                parts.append(' '); return
            cls = n.classes()
            if any('question-number' in c for c in cls):
                return
            if n.tag in ('input', 'select', 'textarea'):
                name = n.attrs.get('name', '')
                meta = self.name_to_meta.get(name)
                if meta is not None and not skip_controls:
                    nums = [int(x) for x in meta['numbers']]
                    if set(nums) == qnums:
                        parts.append('[____]')
                    elif len(nums) == 1:
                        parts.append(f'[Q{nums[0]}]')
                    else:
                        parts.append(f'[Q{nums[0]}-{nums[-1]}]')
                return
            if n.tag == 'img':
                return
            if n.tag == 'label' and any('option-letter' in c for c in cls):
                return
            if skip_options and self._is_option_div(n):
                return
            if n.tag == 'li':
                before = len(parts)
                for c in n.children:
                    rec(c)
                if list_sep and len(parts) > before and n.parent is not None and n.parent.tag in ('ul', 'ol'):
                    sibs = [x for x in n.parent.children if isinstance(x, Node) and x.tag == 'li']
                    if sibs and sibs[-1] is not n:
                        parts.append('; ')
                return
            block = n.tag in ('p', 'div', 'li', 'ul', 'ol', 'tr', 'td', 'th', 'table', 'h1', 'h2', 'h3', 'h4', 'h5', 'h6', 'section')
            for c in n.children:
                if block:
                    parts.append(' ')
                rec(c)
            if block:
                parts.append(' ')

        rec(node)
        return norm_ws(''.join(parts))

    def options_for(self, q: dict, ctrls: list[Node]) -> list[str]:
        kind = q.get('kind')
        if kind == 'select':
            opts = []
            if ctrls:
                for o in ctrls[0].iter():
                    if o.tag != 'option':
                        continue
                    val = o.attrs.get('value', '').strip()
                    label = norm_ws(o.text())
                    if not val or not label or label in ('— choose —', '- choose -', 'choose') or label.lower().startswith('—'):
                        continue
                    opts.append(label)
            if len(opts) >= 2:
                return opts
            return [str(x) for x in q.get('values', []) if str(x).strip()]
        if kind in ('radio', 'checkbox'):
            opts = []
            for ctrl in ctrls:
                value = ctrl.attrs.get('value', '').strip()
                opt_div = None
                p = ctrl.parent
                while p is not None:
                    if self._is_option_div(p):
                        opt_div = p; break
                    p = p.parent
                label = ''
                if opt_div is not None:
                    spans = [s for s in opt_div.iter() if s.tag == 'span' and not any('option-letter' in c for c in s.classes())]
                    if spans:
                        label = norm_ws(spans[0].text())
                if label and value and label.lower() != value.lower():
                    text = f'{value}: {label}'
                else:
                    text = value or label
                if text and text not in opts:
                    opts.append(text)
            if len(opts) < 2:
                opts = [str(v).strip() for v in q.get('values', []) if str(v).strip()]
            return opts
        return []

    def _closest_ancestor(self, n: Node, tags: set[str], stop: Node | None = None) -> Node | None:
        p = n.parent
        while p is not None and p is not stop:
            if p.tag in tags:
                return p
            p = p.parent
        return None

    @staticmethod
    def _heading_like(prev: Node, text: str) -> bool:
        if not text or len(text) > 120:
            return False
        low = text.lower()
        if any(
            phrase in low
            for phrase in (
                'for each answer',
                'for each gap',
                'no more than',
                'write the correct',
                'choose the correct',
                'complete the ',
                'answer the ',
                'label the ',
                'look at the ',
            )
        ):
            return False
        if re.match(
            r'^(choose|write|complete|answer|use|label|look|read|select|which|give|match|identify|listen|decide|classify|categorise|categorize|copy|pick|find|drag|drop|put|move|circle|tick|mark)\b',
            low,
        ):
            return False
        has_heading_tag = prev.tag in ('h1', 'h2', 'h3', 'h4', 'h5', 'h6') or any(
            x.tag in ('strong', 'b', 'h1', 'h2', 'h3', 'h4', 'h5', 'h6') for x in prev.iter()
        )
        if has_heading_tag:
            return True
        return not text.endswith('.') and len(text) <= 90

    def _nearby_heading(self, li: Node) -> str:
        # Find nearest list ancestor, then walk preceding siblings inside the same cell/content wrapper.
        list_node = li.parent
        while list_node is not None and list_node.tag not in ('ul', 'ol'):
            list_node = list_node.parent
        if list_node is None:
            return ''
        cur = list_node
        for _ in range(3):
            p = cur.parent
            if p is None or any(f'ielts-{self.skill}-question-section' in c for c in p.classes()):
                break
            sibs = p.children
            try:
                idx = next(i for i, c in enumerate(sibs) if c is cur)
            except StopIteration:
                break
            found = ''
            for prev in reversed(sibs[:idx]):
                if not isinstance(prev, Node):
                    continue
                if prev.tag in ('script', 'style'):
                    continue
                if has_ctrl(prev, self.ctrl_names) or has_qnum(prev):
                    continue
                t = norm_ws(prev.text())
                if not t:
                    continue
                if self._heading_like(prev, t):
                    found = t
                break
            if found:
                return found
            cur = p
            if p.tag in ('td', 'th'):
                break
        return ''

    def _table_prompt(self, table: Node, cell: Node, q: dict) -> str:
        rows: list[Node] = []
        for tr in table.iter():
            if tr.tag != 'tr':
                continue
            p = tr.parent
            ok = True
            while p is not None and p is not table:
                if p.tag == 'table':
                    ok = False
                    break
                p = p.parent
            if ok:
                rows.append(tr)
        if not rows:
            return self.serialize(cell, q, skip_controls=False)
        grid: list[dict[int, Node]] = []
        spans: dict[int, tuple[int, Node]] = {}
        own_cells: list[list[Node]] = []
        for tr in rows:
            row: dict[int, Node] = {}
            for col, (rem, cnode) in spans.items():
                row[col] = cnode
            next_spans = {col: (rem - 1, cnode) for col, (rem, cnode) in spans.items() if rem > 1}
            cursor = 0
            cells = [c for c in tr.children if isinstance(c, Node) and c.tag in ('td', 'th')]
            own_cells.append(cells)
            for c in cells:
                while cursor in row:
                    cursor += 1
                try:
                    cs = max(1, int(c.attrs.get('colspan', '1') or 1))
                except Exception:
                    cs = 1
                try:
                    rs = max(1, int(c.attrs.get('rowspan', '1') or 1))
                except Exception:
                    rs = 1
                for k in range(cs):
                    row[cursor + k] = c
                    if rs > 1:
                        next_spans[cursor + k] = (rs - 1, c)
                cursor += cs
            spans = next_spans
            grid.append(row)
        max_cols = max((max(r.keys()) + 1 for r in grid if r), default=0)

        def row_is_header_candidate(idx: int) -> bool:
            cells = own_cells[idx]
            if not cells or has_ctrl(rows[idx], self.ctrl_names):
                return False
            return all(c.tag == 'th' for c in cells)

        # Column headers come from leading header rows (contiguous from the top).
        header_cols: dict[int, list[str]] = {}
        for idx in range(len(rows)):
            if idx > 0 and not row_is_header_candidate(idx):
                break
            if not row_is_header_candidate(idx):
                break
            cells = own_cells[idx]
            if len(cells) == 1 and max_cols > 1:
                # A full-width heading row is a table/section title, not column labels.
                continue
            rowmap = grid[idx]
            for c in cells:
                t = norm_ws(c.text())
                if not t:
                    continue
                for col, cn in rowmap.items():
                    if cn is c:
                        vals = header_cols.setdefault(col, [])
                        if t not in vals:
                            vals.append(t)

        cur_idx = None
        cur_cols: list[int] = []
        for idx, rowmap in enumerate(grid):
            cols = sorted(col for col, cn in rowmap.items() if cn is cell)
            if cols:
                cur_idx = idx
                cur_cols = cols
                break
        if cur_idx is None:
            return self.serialize(cell, q, skip_controls=False)

        # Find nearest preceding single-cell heading row (section title).
        section_title = ''
        for idx in range(cur_idx - 1, -1, -1):
            cells = own_cells[idx]
            if len(cells) == 1 and cells[0] is not cell and not has_ctrl(cells[0], self.ctrl_names):
                t = norm_ws(cells[0].text()).rstrip(':').strip()
                if t:
                    section_title = t
                    break

        rowmap = grid[cur_idx]
        cols = sorted(rowmap.keys())
        segs: list[str] = []
        seen_cells: set[int] = set()
        target_added = False

        def emit(cnode: Node, col: int, is_target: bool):
            nonlocal target_added
            if cnode is None:
                return
            if is_target and target_added:
                return
            if not is_target and id(cnode) in seen_cells:
                return
            txt = self.serialize(cnode, q, skip_controls=False, list_sep=True)
            if not txt and not is_target:
                return
            if is_target:
                if not txt:
                    txt = '[____]'
                target_added = True
            else:
                seen_cells.add(id(cnode))
            labels = header_cols.get(col, [])
            label = ' / '.join(labels) if labels else ''
            if is_target and len(cur_cols) > 1:
                all_labels: list[str] = []
                for cc in cur_cols:
                    for ll in header_cols.get(cc, []):
                        if ll not in all_labels:
                            all_labels.append(ll)
                label = ' / '.join(all_labels)
            if label:
                segs.append(f'{label}: {txt}')
            else:
                segs.append(txt)

        # If the target row has no column labels at all and its first cell is a plain
        # row-label cell, keep that as row context and only show the question column.
        if not header_cols and len(cols) > 1:
            first_cell = rowmap.get(cols[0])
            if (
                first_cell is not None
                and first_cell is not cell
                and not has_ctrl(first_cell, self.ctrl_names)
            ):
                rt = self.serialize(first_cell, q, skip_controls=False, list_sep=True)
                if rt:
                    segs.append('Row: ' + rt)
                    seen_cells.add(id(first_cell))
        for col in cols:
            cnode = rowmap.get(col)
            if cnode is not None and id(cnode) in seen_cells and cnode is not cell:
                continue
            if cnode is cell and col != cur_cols[0] and not header_cols:
                continue
            emit(cnode, col, cnode is cell)
        if not target_added:
            txt = self.serialize(cell, q, skip_controls=False, list_sep=True) or '[____]'
            segs.append(txt)
        parts = []
        if section_title:
            parts.append(section_title)
        parts.extend(segs)
        return norm_ws('Table: ' + ' | '.join(parts))

    def _row_contains(self, tr: Node, cell: Node) -> bool:
        return any(x is cell for x in tr.iter())

    def _trim_flow_box(self, text: str) -> str:
        # keep flow-chart box text; drop leading/trailing arrows if they ended up attached
        t = norm_ws(text)
        t = re.sub(r'^(?:↓|→|➜)\s*', '', t)
        t = re.sub(r'\s*(?:↓|→|➜)$', '', t)
        return t.strip()

    def build_prompt_and_options(self, q: dict):
        kind = q['kind']
        nums = [int(x) for x in q['numbers']]
        ctrls = self.controls(q)
        if not ctrls:
            raise ValueError(f'no controls for q {nums} name {q["name"]}')
        options = self.options_for(q, ctrls)
        # matching headings select inside reading transcript
        if kind == 'select' and q['name'] in self.transcript_labels:
            label = self.transcript_labels[q['name']]
            return f'Section {label}', options
        first = ctrls[0]
        # find option div / table / item context
        # 1) matching table radio grid or any control inside a table
        if kind == 'radio':
            # table ancestor
            table = self._closest_ancestor(first, {'table'})
            if table is not None and any('matching-table' in c for c in table.classes()):
                cell = first
                p = first.parent
                while p is not None and p.tag not in ('td', 'th'):
                    cell = p; p = p.parent
                cell = self._closest_ancestor(first, {'td', 'th'}) or first
                # prompt from matching-question-cell
                question_cell = None
                for td in cell.parent.iter() if cell.parent else []:
                    if any('matching-question-cell' in c for c in td.classes()):
                        question_cell = td; break
                if question_cell is None:
                    tr = self._closest_ancestor(first, {'tr'})
                    if tr is not None:
                        for td in tr.children:
                            if isinstance(td, Node) and any('matching-question-cell' in c for c in td.classes()):
                                question_cell = td; break
                if question_cell is not None:
                    return self.serialize(question_cell, q, skip_controls=True), options
        # 2) select matching headings drop zone standalone in section/list/etc
        # Find nearest question item ancestor div (standalone) vs inline span
        item_div = None
        p = first.parent
        while p is not None and p is not self.doc:
            if p.tag == 'div' and any(c == f'ielts-{self.skill}-question-item' for c in p.classes()):
                item_div = p; break
            p = p.parent
        # Determine if this control is inline within a content block (p/li/td) rather than in a standalone item div
        # If item_div exists and its parent chain includes .ielts-questions or matching-dnd-questions or transcript drop zone context -> standalone
        standalone = False
        if item_div is not None:
            parent = item_div.parent
            if parent is not None and (
                any(f'ielts-{self.skill}-questions' in c for c in parent.classes())
                or any('matching-dnd-questions' in c for c in parent.classes())
                or parent.tag == 'div' and any(f'ielts-{self.skill}-questions' in c for c in parent.classes())
            ):
                standalone = True
            # If item_div is direct child of a questions container via deeper wrapper? inspect class
            if any('ielts-reading-questions' in c for c in (parent.classes() if parent else [])):
                standalone = True
            # Inline controls are span.question-item inside p/li/td/div content; item_div won't be found for span
        # 3) inline context block for controls inside p/li/td/table/other content
        if not standalone:
            # Table completion questions need surrounding row/column context even when the
            # control sits inside a paragraph or list item nested in a cell.
            table = self._closest_ancestor(first, {'table'})
            if table is not None:
                cell = self._closest_ancestor(first, {'td', 'th'})
                if cell is not None:
                    return self._table_prompt(table, cell, q), options
            # Prefer the nearest paragraph / list item.
            block = self._closest_ancestor(first, {'p', 'li'})
            if block is not None:
                txt = self.serialize(block, q, skip_controls=False)
                if block.tag == 'li':
                    txt = re.sub(r'[;\s]+$', '', txt)
                    head = self._nearby_heading(block)
                    if head and txt:
                        sep = ' ' if head.endswith((':', '.', '?', '!')) else ': '
                        txt = f'{head}{sep}{txt}'
                if txt:
                    return txt, options
            if block is None:
                # flow-chart boxes / custom divs: choose nearest div inside section-content with text
                # (never climb out of the question section to the whole page!)
                p2 = first.parent
                while p2 is not None and p2 is not self.doc:
                    if p2.tag == 'div' and any(f'ielts-{self.skill}-question-section' in x for x in p2.classes()):
                        break
                    if p2.tag == 'div' and any(f'ielts-{self.skill}-question-item' in c for c in p2.classes()):
                        break
                    if p2.tag == 'div' and norm_ws(p2.text()):
                        block = p2
                        break
                    p2 = p2.parent
            if block is not None:
                txt = self.serialize(block, q, skip_controls=False)
                txt = self._trim_flow_box(txt)
                if txt:
                    return txt, options
        # 4) standalone item (or fallback): item_div or closest question-item container
        item = item_div
        if item is None:
            p = first.parent
            while p is not None and p is not self.doc:
                if any(c == f'ielts-{self.skill}-question-item' for c in p.classes()):
                    item = p; break
                p = p.parent
        if item is not None:
            txt = self.serialize(item, q, skip_controls=True)
            if txt:
                return txt, options
        # 5) last fallback: serialize nearest block or text
        block = self._closest_ancestor(first, {'p', 'li', 'td', 'th', 'div'})
        if block is not None:
            txt = self.serialize(block, q, skip_controls=False)
            if txt:
                return txt, options
        return f'Question {nums[0]}', options

    def build_questions_for_part(self, part: int):
        items = []
        for q in sorted(self.questions_meta, key=lambda x: int(x['numbers'][0])):
            nums = [int(x) for x in q['numbers']]
            if self.part_of_num(nums[0]) != part:
                continue
            prompt, options = self.build_prompt_and_options(q)
            kind = q['kind']
            nums0 = [int(x) for x in q['numbers']]
            part0 = self.part_of_num(nums0[0])
            legend = self.legend_for_num(nums0[0], part0)
            if legend and options and all(opt in legend for opt in options):
                options = [f'{opt}: {legend[opt]}' for opt in options]
            placeholder_only = bool(re.fullmatch(r'\[____\]|[Qq]\d+(?:[-–]\d+)?|[.…\s]*', prompt or ''))
            if (not prompt.strip() or placeholder_only) and len(nums0) == 1:
                instr_low = self.instructions_for_num(nums0[0], part0).lower()
                noun = 'diagram'
                for cand in ('flow-chart', 'flow chart', 'map', 'plan', 'diagram', 'chart', 'picture'):
                    if cand in instr_low:
                        noun = cand
                        break
                prompt = f'Label {nums0[0]} on the {noun}'
            out_kind = 'text' if kind == 'text' else ('multi' if kind == 'checkbox' else 'radio')
            evidence, explanation = self.group_answer_fields(nums)
            answer = self.combined_answer(nums)
            instructions = self.instructions_for_num(nums[0], part)
            items.append({
                'number': nums[0],
                'numbers': nums,
                'kind': out_kind,
                'prompt': prompt,
                'options': options,
                'answer': answer,
                'evidence': evidence,
                'explanation': explanation,
                'instructions': instructions,
            })
        return items

    def transcript_paragraphs(self, part: int) -> list[str]:
        root = None
        for n in self.doc.iter():
            if n.attrs.get('id') == f'ielts-{self.skill}-transcript-{part}':
                root = n; break
        if root is None:
            return []
        blocks: list[str] = []
        def walk(n: Node):
            if n.tag in ('script', 'style', 'select', 'option', 'input'):
                return
            if has_ctrl(n, self.ctrl_names) or has_qnum(n):
                # skip question widgets entirely (may contain question item with text? e.g. drop zones only)
                return
            if n.tag in ('p', 'h1', 'h2', 'h3', 'h4', 'h5', 'h6'):
                t = norm_ws(n.text())
                if t: blocks.append(t)
                return
            if n.tag in ('ul', 'ol'):
                for li in n.iter():
                    if li.tag == 'li':
                        # only top-level li for this list
                        p = li.parent
                        ok = True
                        while p is not None and p is not n:
                            if p.tag in ('ul', 'ol'): ok = False; break
                            p = p.parent
                        if ok:
                            t = norm_ws(li.text())
                            if t: blocks.append(('• ' if n.tag == 'ul' else '') + t)
                return
            if n.tag == 'table':
                for tr in n.iter():
                    if tr.tag != 'tr': continue
                    p = tr.parent; ok = True
                    while p is not None and p is not n:
                        if p.tag == 'table': ok = False; break
                        p = p.parent
                    if not ok: continue
                    cells = [norm_ws(c.text()) for c in tr.children if isinstance(c, Node) and c.tag in ('td', 'th')]
                    cells = [c for c in cells if c]
                    if cells: blocks.append(' | '.join(cells))
                return
            # wrapper div: if it's a question item wrapper skip already caught by has_ctrl/has_qnum
            # plain container div: recurse children; if it has direct text plus no block children, emit text
            has_block_child = any(isinstance(c, Node) and c.tag in ('p','div','ul','ol','table','h1','h2','h3','h4','h5','h6') for c in n.children)
            if not has_block_child:
                t = norm_ws(n.text())
                if t: blocks.append(t)
                return
            for c in n.children:
                if isinstance(c, Node):
                    walk(c)
        for c in root.children:
            if isinstance(c, Node):
                walk(c)
            else:
                t = norm_ws(c)
                if t: blocks.append(t)
        return blocks

    def listening_audio_for_part(self, part: int) -> str:
        # DOM audio elements have id ...-audio-{part} or parent announcement; prefer <audio id=...>
        for n in self.doc.iter():
            if n.tag == 'audio':
                aid = n.attrs.get('id', '')
                src = n.attrs.get('src', '').strip()
                if not src:
                    for c in n.children:
                        if isinstance(c, Node) and c.tag == 'source' and c.attrs.get('src'):
                            src = c.attrs['src'].strip(); break
                if src and aid.endswith(f'-audio-{part}'):
                    return src
        # fallback audio order by part announcements
        audios = []
        for n in self.doc.iter():
            if n.tag == 'audio':
                src = n.attrs.get('src', '').strip()
                if not src:
                    for c in n.children:
                        if isinstance(c, Node) and c.tag == 'source' and c.attrs.get('src'):
                            src = c.attrs['src'].strip(); break
                if src: audios.append(src)
        return audios[part - 1] if 0 <= part - 1 < len(audios) else ''

    def build_sections(self):
        out = []
        max_part = 3 if self.skill == 'reading' else 4
        # analyze distinct parts from qpart values
        parts = sorted({self.part_of_num(int(q['numbers'][0])) for q in self.questions_meta})
        for part in parts:
            qs = self.build_questions_for_part(part)
            if not qs:
                continue
            if self.skill == 'reading':
                paras = self.transcript_paragraphs(part)
                # group instructions at exam level = '' (per-question instructions used)
                out.append({
                    'id': f'{self.slug}-p{part}-s{part}', # note: old ids used -pN-sN where s=part? old had p1-s1 etc yes
                    'title': f'{self.title} · Passage {part}',
                    'part': part,
                    'passageTitle': paras[0][:120] if paras else 'Reading Passage',
                    'paragraphs': paras,
                    'instructions': '',
                    'questions': qs,
                })
            else:
                audio = self.listening_audio_for_part(part)
                out.append({
                    'id': f'{self.slug}-p{part}-s{part}',
                    'title': f'{self.title} · Part {part}',
                    'part': part,
                    'audioPath': audio,
                    'startTimeSec': 0,
                    'transcript': self.transcript_paragraphs(part),
                    'instructions': '',
                    'questions': qs,
                })
        return out


def content_image_count(tp: TestParser) -> int:
    """Counts content images in question sections or passage/transcript blocks."""
    count = 0
    for img in tp.doc.iter():
        if img.tag != 'img':
            continue
        node = img.parent
        while node is not None:
            classes = node.classes()
            sid = node.attrs.get('id', '')
            if (
                any(f'ielts-{tp.skill}-question-section' in c for c in classes)
                or any(f'ielts-{tp.skill}-questions' in c for c in classes)
                or sid.startswith(f'ielts-{tp.skill}-transcript')
            ):
                count += 1
                break
            node = node.parent
    return count


def build_all(skill: str, limit: int | None = None):
    """Builds sections for whole site tests that are fully text/audio self-contained.

    Tests containing any content image (maps, plans, diagrams, picture choices) are dropped
    because the mod has no bundled image renderer. Listening tests with any missing/non-HTTP
    part audio are dropped as whole tests so every surviving 40-mark test is fully playable.
    """
    idx = json.loads((CACHE / 'index.json').read_text())['tests']
    tests = [t for t in idx if t['skill'] == skill]
    if limit:
        tests = tests[:limit]
    out = []
    errors = []
    stats = {'tests': len(tests), 'skipped_images': 0, 'skipped_audio': 0}
    for t in tests:
        try:
            tp = TestParser(skill, t['slug'], SITE / skill / t['slug'])
            if content_image_count(tp) > 0:
                stats['skipped_images'] += 1
                continue
            sections = tp.build_sections()
            if skill == 'listening' and any(
                not str(section.get('audioPath', '') or '').strip().startswith('http')
                for section in sections
            ):
                stats['skipped_audio'] += 1
                continue
            out.extend(sections)
        except Exception as e:
            errors.append((t['slug'], repr(e)))
    return out, errors, stats

def export_all(skills: list[str], out_res: Path) -> None:
    out_res.mkdir(parents=True, exist_ok=True)
    for skill in skills:
        data, errors, stats = build_all(skill)
        if errors:
            raise SystemExit(f'{skill}: {len(errors)} test(s) failed to parse: {errors[:5]}')
        text = json.dumps(data, ensure_ascii=False, separators=(',', ':'))
        out = out_res / f'{skill}_fallback.json'
        out.write_text(text, encoding='utf-8')
        tests = {x['id'].rsplit('-p', 1)[0] for x in data}
        marks = sum(sum(len(q['numbers']) for q in x['questions']) for x in data)
        playable = sum(1 for x in data if str(x.get('audioPath', '')).startswith('http')) if skill == 'listening' else len(data)
        print(
            f'{skill}: cached_tests={stats["tests"]} kept_tests={len(tests)} '
            f'skipped_images={stats["skipped_images"]} skipped_audio={stats["skipped_audio"]} '
            f'sections={len(data)} question_objects={sum(len(x["questions"]) for x in data)} '
            f'marks={marks} playable_sections={playable} bytes={len(text.encode("utf-8"))}'
        )


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument('--skill', choices=['reading', 'listening', 'both'], default='both')
    ap.add_argument('--out-res', type=Path, default=ROOT / 'src/main/resources/assets/spelllearn/ielts')
    args = ap.parse_args()
    if not (SITE / 'reading').is_dir() and not (SITE / 'listening').is_dir():
        raise SystemExit('Missing site cache; run python3 tools/scrape_engnovate_site.py first')
    skills = ['reading', 'listening'] if args.skill == 'both' else [args.skill]
    export_all(skills, args.out_res)
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
