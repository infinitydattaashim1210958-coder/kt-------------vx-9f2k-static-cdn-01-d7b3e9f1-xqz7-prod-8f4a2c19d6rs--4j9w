use crate::models::{OutlineNode, PageLink};
use crate::security::sanitization::sanitize_external_uri;

/// Filters outline entries to valid target page indices when present.
pub fn filter_valid_outline(nodes: Vec<OutlineNode>, page_count: u32) -> Vec<OutlineNode> {
    nodes
        .into_iter()
        .map(|mut node| {
            if let Some(p) = node.page_index {
                if p >= page_count {
                    node.page_index = None;
                }
            }
            node
        })
        .collect()
}

/// Sanitizes external link URIs and marks them as requiring explicit user confirmation.
pub fn sanitize_page_links(links: Vec<PageLink>, page_count: u32) -> Vec<PageLink> {
    links
        .into_iter()
        .filter_map(|mut link| {
            if let Some(target) = link.target_page_index {
                if target >= page_count {
                    link.target_page_index = None;
                }
            }
            if let Some(raw_uri) = link.external_uri.take() {
                link.external_uri = sanitize_external_uri(&raw_uri);
                link.requires_user_confirmation = link.external_uri.is_some();
            } else {
                link.requires_user_confirmation = false;
            }
            if link.target_page_index.is_none() && link.external_uri.is_none() {
                None
            } else {
                Some(link)
            }
        })
        .collect()
}
