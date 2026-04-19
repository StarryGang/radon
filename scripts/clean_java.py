import os
import re

def clean_file(filepath):
    try:
        with open(filepath, 'r', encoding='utf-8') as f:
            content = f.read()
    except Exception:
        return

    pattern = r'("(?:\\.|[^"\\])*")|(/\*[\s\S]*?\*/)|(//.*)'
    
    def transform(match):
        if match.group(1): return match.group(1)
        comment = match.group(2) or match.group(3)
        if any(link in comment for link in ['http://', 'https://', 'file://']):
            return comment
        return ''

    cleaned = re.sub(pattern, transform, content)
    
    if cleaned != content:
        with open(filepath, 'w', encoding='utf-8') as f:
            f.write(cleaned)

def main():
    # ONLY JAVA FILES
    for root, dirs, files in os.walk('src'):
        for file in files:
            if file.endswith('.java'):
                clean_file(os.path.join(root, file))

if __name__ == "__main__":
    main()
