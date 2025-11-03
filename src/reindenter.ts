export interface ReindentOptions {
  indentSize: number;
  useTabs: boolean;
}

function repeat(s: string, n: number) {
  return new Array(n + 1).join(s);
}

export async function reindentText(text: string, languageId: string, options: ReindentOptions): Promise<string> {
  // Conservative heuristic reindenter.
  // - Normalises line endings to \n
  // - Converts leading tabs/spaces according to options
  // - For brace languages, track { } to set indent level
  // - For Python-like languages, increase indent after lines ending with ':'
  // - Avoid changing lines inside multi-line strings/comments

  // Normalize line endings and remove trailing whitespace
  const normalized = text.replace(/\r\n?/g, '\n');
  const lines = normalized.split('\n');
  const indentUnit = options.useTabs ? '\t' : repeat(' ', options.indentSize);

  const braceLangs = new Set([
    'javascript', 'typescript', 'javascriptreact', 'typescriptreact',
    'java', 'c', 'cpp', 'csharp', 'css', 'json', 'jsonc', 'html', 'xml'
  ]);
  const pyLike = new Set(['python', 'py']);

  let indentLevel = 0;
  let inMultilineString = false;
  let inMultilineComment = false; // For /* */ comments
  let stringDelimiter = ''; // Track what type of string we're in

  const out: string[] = [];

  for (let i = 0; i < lines.length; i++) {
    const raw = lines[i];
    const trimmed = raw.trimEnd(); // Keep trailing spaces that might be significant
    const trimmedStart = trimmed.trimStart();

    // Skip empty lines (preserve them)
    if (trimmedStart === '') {
      out.push('');
      continue;
    }

    // Better multiline string/comment detection
    if (pyLike.has(languageId)) {
      // Python: triple quotes
      const tripleDouble = (raw.match(/"""/g) || []).length;
      const tripleSingle = (raw.match(/'''/g) || []).length;
      if (tripleDouble % 2 === 1 || tripleSingle % 2 === 1) {
        inMultilineString = !inMultilineString;
      }
    } else if (braceLangs.has(languageId)) {
      // Track multiline comments /* */
      const commentStart = raw.indexOf('/*');
      const commentEnd = raw.indexOf('*/');
      
      if (commentStart !== -1 && (commentEnd === -1 || commentEnd < commentStart)) {
        inMultilineComment = true;
      }
      if (commentEnd !== -1 && commentEnd > (commentStart >= 0 ? commentStart : -1)) {
        inMultilineComment = false;
      }

      // For JS/TS: template literals with backticks
      const backticks = (raw.match(/`/g) || []).length;
      if (backticks % 2 === 1) {
        inMultilineString = !inMultilineString;
        if (inMultilineString && !stringDelimiter) {
          stringDelimiter = '`';
        } else if (!inMultilineString) {
          stringDelimiter = '';
        }
      }
    }

    // Don't modify lines inside multiline strings or comments
    if (inMultilineString || inMultilineComment) {
      out.push(raw);
      continue;
    }

    if (braceLangs.has(languageId)) {
      // Count closing braces at start to dedent before line
      const leadingClose = /^\s*}/.test(raw);
      if (leadingClose && indentLevel > 0) {
        indentLevel = Math.max(0, indentLevel - 1);
      }

      const newLine = indentUnit.repeat(indentLevel) + trimmedStart;
      out.push(newLine);

      // Adjust indent level for braces in the line
      // Count only braces that aren't in strings or comments
      let opens = 0;
      let closes = 0;
      let inString = false;
      let stringChar = '';
      
      for (let j = 0; j < raw.length; j++) {
        const char = raw[j];
        if ((char === '"' || char === "'") && (j === 0 || raw[j - 1] !== '\\')) {
          if (!inString) {
            inString = true;
            stringChar = char;
          } else if (char === stringChar) {
            inString = false;
            stringChar = '';
          }
        }
        if (!inString) {
          if (char === '{') opens++;
          if (char === '}') closes++;
        }
      }

      indentLevel += Math.max(0, opens - closes);
      if (indentLevel < 0) indentLevel = 0;
      continue;
    }

    if (pyLike.has(languageId)) {
      // Python indentation rules
      const lastOut = out.length > 0 ? out[out.length - 1] : '';
      const prevEndedWithColon = /:\s*$/.test(lastOut.trimEnd());
      
      // Check for dedent keywords
      const dedentKeywords = ['return', 'pass', 'break', 'continue', 'raise', 'yield', 'assert'];
      const shouldDedent = dedentKeywords.some(keyword => 
        trimmedStart.startsWith(keyword) && 
        (trimmedStart.length === keyword.length || /[^a-zA-Z0-9_]/.test(trimmedStart[keyword.length]))
      );

      // Handle dedent for certain keywords
      if (shouldDedent && indentLevel > 0 && !prevEndedWithColon) {
        indentLevel = Math.max(0, indentLevel - 1);
      }

      if (prevEndedWithColon) {
        // Previous line ended with ':', increase indent for current line
        const newLine = indentUnit.repeat(indentLevel + 1) + trimmedStart;
        out.push(newLine);
        indentLevel += 1;
      } else {
        // Keep same indent level
        const newLine = indentUnit.repeat(indentLevel) + trimmedStart;
        out.push(newLine);
      }

      // If this line ends with ':', next line will be indented (handled above)
      if (trimmedStart.endsWith(':') && !trimmedStart.endsWith('::')) {
        // Next line will be indented
      }
      continue;
    }

    // Default: normalize leading whitespace
    const newLine = indentUnit.repeat(indentLevel) + trimmedStart;
    out.push(newLine);
  }

  return out.join('\n');
}
