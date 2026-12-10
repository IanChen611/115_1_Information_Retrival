package ir.fusionir.lexical.hw2;

import org.apache.lucene.analysis.Analyzer;
import org.apache.lucene.analysis.LowerCaseFilter;
import org.apache.lucene.analysis.TokenFilter;
import org.apache.lucene.analysis.TokenStream;
import org.apache.lucene.analysis.en.PorterStemFilter;
import org.apache.lucene.analysis.standard.StandardTokenizer;
import org.apache.lucene.analysis.tokenattributes.CharTermAttribute;
import org.apache.lucene.analysis.tokenattributes.KeywordAttribute;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

/**
 * {@link Tokenizer} 的實作（沿用 HW2 修正版）。
 *
 * <p>處理順序：切詞 → case folding → 停用詞過濾 → stemming。
 */
public class DefaultTokenizer implements Tokenizer {

    private final TokenizerOptions options;
    private final StopwordList stopwords;

    /**
     * @param options   語言處理開關
     * @param stopwords 停用詞表；{@code options.removeStopwords()} 為 false 時可為 null
     */
    public DefaultTokenizer(TokenizerOptions options, StopwordList stopwords) {
        if (options.removeStopwords() && stopwords == null) {
            throw new IllegalArgumentException("stopwords must not be null when removeStopwords is on");
        }
        this.options = options;
        this.stopwords = stopwords;
    }

    @Override
    public List<Token> tokenize(String text) {
        List<Token> results = new ArrayList<>();
        int count = 0;

        try (Analyzer analyzer = new MyAnalyzer()) {
            TokenStream tokenStream = analyzer.tokenStream("text", text);
            if (options.caseFolding()) {
                tokenStream = new LowerCaseFilter(tokenStream);
            }
            if (options.removeStopwords()) {
                tokenStream = new StopwordMarkFilter(tokenStream, stopwords);
            }
            if (options.stemming()) {
                // PorterStemFilter 不會處理被標成 keyword 的 token
                tokenStream = new PorterStemFilter(tokenStream);
            }
            CharTermAttribute charTermAttr = tokenStream.addAttribute(CharTermAttribute.class);
            KeywordAttribute keywordAttr = tokenStream.addAttribute(KeywordAttribute.class);

            tokenStream.reset();
            while (tokenStream.incrementToken()) {
                count++;
                if (options.removeStopwords() && keywordAttr.isKeyword()) {
                    continue;
                }
                results.add(new Token(charTermAttr.toString(), count));
            }
            tokenStream.end();
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to tokenize text", e);
        }
        return results;
    }

    public static class MyAnalyzer extends Analyzer {
        @Override
        protected TokenStreamComponents createComponents(String fieldName) {
            org.apache.lucene.analysis.Tokenizer source = new StandardTokenizer();
            return new TokenStreamComponents(source, source);
        }
    }

    /** 把停用詞標成 keyword，讓後面的 stemmer 跳過、輸出時丟棄。 */
    private static final class StopwordMarkFilter extends TokenFilter {
        private final StopwordList stopwords;
        private final CharTermAttribute termAttr = addAttribute(CharTermAttribute.class);
        private final KeywordAttribute keywordAttr = addAttribute(KeywordAttribute.class);

        StopwordMarkFilter(TokenStream input, StopwordList stopwords) {
            super(input);
            this.stopwords = stopwords;
        }

        @Override
        public boolean incrementToken() throws IOException {
            if (!input.incrementToken()) {
                return false;
            }
            keywordAttr.setKeyword(stopwords.contains(termAttr.toString()));
            return true;
        }
    }
}
