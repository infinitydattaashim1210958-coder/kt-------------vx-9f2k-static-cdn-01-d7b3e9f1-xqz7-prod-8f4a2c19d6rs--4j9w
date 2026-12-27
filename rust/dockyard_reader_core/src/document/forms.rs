use crate::error::ReaderError;
use crate::models::{FormFieldKind, FormFieldRecord};

pub fn validate_form_update(
    field: &FormFieldRecord,
    new_value: &str,
    new_checked: bool,
) -> Result<FormFieldRecord, ReaderError> {
    if field.read_only {
        return Err(ReaderError::FormError {
            message: "This form field is read-only".to_string(),
        });
    }
    match field.kind {
        FormFieldKind::Unsupported => Err(ReaderError::Unsupported {
            message: "This form field type (e.g. XFA/scripted field) is not supported".to_string(),
        }),
        FormFieldKind::Checkbox | FormFieldKind::Radio => Ok(FormFieldRecord {
            checked: new_checked,
            value: if new_checked {
                "Yes".to_string()
            } else {
                "Off".to_string()
            },
            ..field.clone()
        }),
        FormFieldKind::ComboBox | FormFieldKind::ListBox => {
            if !field.options.is_empty() && !field.options.iter().any(|o| o == new_value) {
                return Err(ReaderError::FormError {
                    message: "Selected option is not valid for this field".to_string(),
                });
            }
            Ok(FormFieldRecord {
                value: new_value.to_string(),
                ..field.clone()
            })
        }
        FormFieldKind::Text | FormFieldKind::MultilineText => {
            if new_value.chars().count() > 8_000 {
                return Err(ReaderError::LimitExceeded {
                    message: "Form field value exceeds maximum allowed length".to_string(),
                });
            }
            Ok(FormFieldRecord {
                value: new_value.to_string(),
                ..field.clone()
            })
        }
    }
}
