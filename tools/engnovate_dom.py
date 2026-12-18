from html.parser import HTMLParser

VOID={'area','base','br','col','embed','hr','img','input','link','meta','param','source','track','wbr'}
class Node:
    __slots__=('tag','attrs','children','parent')
    def __init__(self,tag,attrs=None,parent=None):
        self.tag=tag; self.attrs=dict(attrs or {}); self.children=[]; self.parent=parent
    def classes(self):
        return set((self.attrs.get('class') or '').split())
    def iter(self):
        yield self
        for c in self.children:
            if isinstance(c,Node):
                yield from c.iter()
    def text(self):
        out=[]
        def rec(n):
            for c in n.children:
                if isinstance(c,str): out.append(c)
                else:
                    if c.tag in ('script','style'): continue
                    if c.tag=='br': out.append('\n'); continue
                    rec(c)
        rec(self); return ''.join(out)
    def find_all(self,pred):
        return [n for n in self.iter() if pred(n)]
    def first(self,pred):
        for n in self.iter():
            if pred(n): return n
        return None
    def ancestors(self):
        p=self.parent
        while p:
            yield p; p=p.parent

class Builder(HTMLParser):
    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.root=Node('root'); self.stack=[self.root]
    def handle_starttag(self,tag,attrs):
        n=Node(tag,attrs,self.stack[-1]); self.stack[-1].children.append(n)
        if tag not in VOID:
            self.stack.append(n)
    def handle_startendtag(self,tag,attrs):
        n=Node(tag,attrs,self.stack[-1]); self.stack[-1].children.append(n)
    def handle_endtag(self,tag):
        if tag in VOID: return
        for i in range(len(self.stack)-1,0,-1):
            if self.stack[i].tag==tag:
                self.stack=self.stack[:i]; return
    def handle_data(self,data):
        self.stack[-1].children.append(data)
    def handle_entityref(self,name):
        pass
    def handle_charref(self,name):
        pass

def parse_html(s):
    b=Builder(); b.feed(s); b.close(); return b.root
