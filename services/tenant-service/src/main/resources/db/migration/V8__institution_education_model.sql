-- What the grading periods rules need to know of the institution besides its funding: the model it
-- follows and the kind of offer. Both are empty until the administrator registers them; empty
-- counts as the national model and the ordinary offer.
ALTER TABLE ten.institution
    ADD COLUMN education_model text
        CHECK (education_model IN ('HISPANA', 'INTERCULTURAL_BILINGUE')),
    ADD COLUMN offer_type text
        CHECK (offer_type IN ('ORDINARIA', 'EXTRAORDINARIA'));
