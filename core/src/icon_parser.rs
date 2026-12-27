use quick_xml::XmlVersion;
use quick_xml::events::{BytesStart, Event};
use quick_xml::reader::Reader;

use crate::error::CoreError;
use crate::model::{IconMapping, IconPackIndex};

const MAX_XML_BYTES: usize = 8 * 1024 * 1024;
const MAX_MAPPINGS: usize = 50_000;

#[optimize(size)]
fn parse_tag(e: &BytesStart<'_>, index: &mut IconPackIndex) {
    match e.name().as_ref() {
        "item" => {
            if index.mappings.len() >= MAX_MAPPINGS {
                return;
            }
            let mut component = None;
            let mut drawable = None;
            for attr_res in e.attributes() {
                let Ok(attr) = attr_res else { continue };
                let Ok(val) = attr.normalized_value(XmlVersion::Implicit1_0) else {
                    continue;
                };
                match attr.key.as_ref() {
                    "component" => component = normalize_component(&val),
                    "drawable" if !val.trim().is_empty() => drawable = Some(val.trim().to_owned()),
                    _ => {}
                }
            }
            if let (Some(c), Some(d)) = (component, drawable) {
                index.mappings.push(IconMapping {
                    component: c,
                    drawable: d,
                });
            }
        }
        "iconback" => {
            for attr_res in e.attributes() {
                let Ok(attr) = attr_res else { continue };
                if attr.key.as_ref().starts_with("img")
                    && let Ok(val) = attr.normalized_value(XmlVersion::Implicit1_0)
                    && !val.trim().is_empty()
                {
                    index.icon_back.push(val.trim().to_owned());
                }
            }
        }
        "iconmask" => {
            for attr_res in e.attributes() {
                let Ok(attr) = attr_res else { continue };
                if attr.key.as_ref() == "img1"
                    && let Ok(val) = attr.normalized_value(XmlVersion::Implicit1_0)
                    && !val.trim().is_empty()
                {
                    index.icon_mask = Some(val.trim().to_owned());
                }
            }
        }
        "iconupon" => {
            for attr_res in e.attributes() {
                let Ok(attr) = attr_res else { continue };
                if attr.key.as_ref() == "img1"
                    && let Ok(val) = attr.normalized_value(XmlVersion::Implicit1_0)
                    && !val.trim().is_empty()
                {
                    index.icon_upon = Some(val.trim().to_owned());
                }
            }
        }
        "scale" => {
            for attr_res in e.attributes() {
                let Ok(attr) = attr_res else { continue };
                if attr.key.as_ref() == "factor"
                    && let Ok(val) = attr.normalized_value(XmlVersion::Implicit1_0)
                    && let Ok(parsed) = val.trim().parse::<f32>()
                    && parsed.is_finite()
                    && (0.1..=2.0).contains(&parsed)
                {
                    index.scale = parsed;
                }
            }
        }
        _ => {}
    }
}

fn normalize_component(raw: &str) -> Option<String> {
    let inner = raw
        .trim()
        .strip_prefix("ComponentInfo{")?
        .strip_suffix('}')?;
    let (pkg, cls) = inner.split_once('/')?;
    if pkg.is_empty() || cls.is_empty() {
        return None;
    }
    let normalized_cls = if cls.starts_with('.') {
        format!("{pkg}{cls}")
    } else {
        cls.to_owned()
    };
    Some(format!("{pkg}/{normalized_cls}"))
}

#[optimize(size)]
pub fn parse_appfilter_xml(package_name: &str, xml: &str) -> Result<IconPackIndex, CoreError> {
    if xml.len() > MAX_XML_BYTES {
        return Err(CoreError::PayloadTooLarge);
    }

    let mut index = IconPackIndex {
        package_name: package_name.to_owned(),
        mappings: Vec::new(),
        icon_back: Vec::new(),
        icon_mask: None,
        icon_upon: None,
        scale: 1.0,
    };

    let mut reader = Reader::from_str(xml);
    reader.config_mut().trim_text(true);

    loop {
        match reader.read_event() {
            Ok(Event::Empty(ref e)) | Ok(Event::Start(ref e)) => parse_tag(e, &mut index),
            Ok(Event::Eof) => break,
            Err(e) => return Err(CoreError::XmlParse(e.to_string())),
            _ => {}
        }
    }

    Ok(index)
}

#[cfg(test)]
#[allow(clippy::unwrap_used, clippy::expect_used)]
mod tests {
    use super::*;

    #[test]
    fn parses_appfilter_items_and_layers() {
        let xml = r#"
            <?xml version="1.0" encoding="utf-8"?>
            <resources>
                <iconback img1="back1" img2="back2" />
                <iconmask img1="mask" />
                <iconupon img1="upon" />
                <scale factor="0.82" />
                <item component="ComponentInfo{com.ornek/.Main}" drawable="ornek_icon" />
                <item component="ComponentInfo{tr.app/tr.app.Home}" drawable="tr_home"></item>
                <item component="bad_component" drawable="ignored" />
            </resources>
        "#;
        let idx = parse_appfilter_xml("com.iconpack.test", xml).unwrap();
        assert_eq!(idx.icon_back, vec!["back1", "back2"]);
        assert_eq!(idx.icon_mask.as_deref(), Some("mask"));
        assert_eq!(idx.icon_upon.as_deref(), Some("upon"));
        assert!((idx.scale - 0.82).abs() < 1e-5);
        assert_eq!(idx.mappings.len(), 2);
        assert_eq!(idx.mappings[0].component, "com.ornek/com.ornek.Main");
        assert_eq!(idx.mappings[1].component, "tr.app/tr.app.Home");
    }
}
