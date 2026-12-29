# snippet::путь[строки,язык]: фрагмент файла проекта, над ним путь и ссылка на эти же строки в репозитории.
require 'asciidoctor/extensions'

class SnippetMacro < Asciidoctor::Extensions::BlockMacroProcessor
  use_dsl
  named :snippet
  name_positional_attributes 'lines', 'language'

  # Столько знаков помещается в строке кода
  MAX_WIDTH = 116
  # Чуть более длинные строки печатаются мелче
  MAX_AUTOFIT_WIDTH = 132
  # Более длинный фрагмент может перейти на следующую страницу
  MAX_UNBROKEN = 16

  def process parent, target, attrs
    doc = parent.document
    file = File.join doc.base_dir, 'build/source', target
    first, last = attrs['lines'].split('-').map(&:to_i)
    all = File.readlines file, chomp: true, encoding: 'UTF-8'
    raise "#{target}: нет строк #{attrs['lines']}" if last > all.size || first > last
    code = all[(first - 1)..(last - 1)].map {|line| line.gsub("\t", '  ') }
    raise "#{target}: фрагмент #{attrs['lines']} начинается или кончается пустой строкой" if code.first.empty? || code.last.empty?
    indent = code.reject {|line| line.strip.empty? }.map {|line| line[/\A */].size }.min
    code = code.map {|line| line[indent..] || '' }
    code.each {|line| raise "#{target}: строка длиннее #{MAX_AUTOFIT_WIDTH}: #{line}" if line.size > MAX_AUTOFIT_WIDTH }
    options = code.size > MAX_UNBROKEN ? '' : '%unbreakable'
    options += '%autofit' if code.any? {|line| line.size > MAX_WIDTH }
    url = "#{doc.attr 'repository'}/blob/#{doc.attr 'source-revision'}/#{target}#L#{first}-L#{last}"
    parse_content parent, [
      ".link:++#{url}++[#{target}, строки #{first}–#{last}]",
      "[source#{options},#{attrs['language'] || 'java'}]",
      '-----', *code, '-----'
    ]
    nil
  end
end

Asciidoctor::Extensions.register { block_macro SnippetMacro }
