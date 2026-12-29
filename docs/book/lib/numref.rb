# num:идентификатор[слово]: ссылка на таблицу, рисунок, главу или раздел словом в нужном падеже и номером.
# С пустыми скобками остаётся один номер.
require 'asciidoctor/extensions'

class NumberMacro < Asciidoctor::Extensions::InlineMacroProcessor
  use_dsl
  named :num
  name_positional_attributes 'word'

  def process parent, target, attrs
    node = parent.document.catalog[:refs][target]
    raise "num: нет цели #{target}" unless node
    number = node.context == :section ? node.sectnum('.', false) : node.number
    word = attrs['word'].to_s
    create_anchor parent, (word.empty? ? number.to_s : "#{word}\u00a0#{number}"), type: :xref, target: "##{target}",
      attributes: { 'refid' => target, 'fragment' => target }
  end
end

Asciidoctor::Extensions.register { inline_macro NumberMacro }
