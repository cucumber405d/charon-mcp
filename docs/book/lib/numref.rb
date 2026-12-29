# num:идентификатор[слово]: ссылка на таблицу, рисунок или раздел словом в нужном падеже и номером.
require 'asciidoctor/extensions'

class NumberMacro < Asciidoctor::Extensions::InlineMacroProcessor
  use_dsl
  named :num
  name_positional_attributes 'word'

  def process parent, target, attrs
    node = parent.document.catalog[:refs][target]
    raise "num: нет цели #{target}" unless node
    number = node.context == :section ? node.sectnum('.', false) : node.number
    create_anchor parent, "#{attrs['word']}\u00a0#{number}", type: :xref, target: "##{target}",
      attributes: { 'refid' => target, 'fragment' => target }
  end
end

Asciidoctor::Extensions.register { inline_macro NumberMacro }
